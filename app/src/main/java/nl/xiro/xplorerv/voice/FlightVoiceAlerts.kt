package nl.xiro.xplorerv.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.time.Clocks
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class VoiceEngineState {
    Idle,
    Initializing,
    Ready,
    Failed,
}

/**
 * One on-device TTS engine, owned here and used only on the main thread.
 * Missing engine, voices, or language fail over to the engine default and never crash.
 */
class FlightVoiceAlerts internal constructor(
    context: Context,
    private val engineFactory: VoiceTtsEngineFactory,
    private val audioFocus: VoiceAudioFocus,
    private val clock: () -> Long,
    private val mainHandler: Handler,
) {
    constructor(context: Context) : this(
        context = context,
        engineFactory = AndroidVoiceTtsEngineFactory(context.applicationContext),
        audioFocus = AndroidVoiceAudioFocus(context.applicationContext),
        clock = { Clocks.elapsedRealtime() },
        mainHandler = Handler(Looper.getMainLooper()),
    )

    private val machine = VoiceAlertMachine()
    private val waiters = mutableListOf<CompletableDeferred<Boolean>>()

    @Volatile
    var state: VoiceEngineState = VoiceEngineState.Idle
        private set

    private var engine: VoiceTtsEngine? = null
    private var pendingPhrase: String? = null
    private var pendingSettings: AppSettings? = null
    private var lastSettings: AppSettings? = null
    private var lastFailedAtMs: Long = 0L
    private var lastLanguageResult: Int? = null
    private var languageFallbackUsed = false

    @Volatile
    private var cachedEnginePackage: String = "—"

    @Volatile
    private var cachedVoiceCount: Int = 0

    @Volatile
    private var lastError: String? = null

    @Volatile
    private var lastOnInitStatus: Int? = null

    private var initFailCount = 0
    private var retriesExhausted = false

    fun onSample(settings: AppSettings, sample: VoiceAlertSample) {
        postToVoiceThread {
            lastSettings = settings
            if (!settings.voiceAlertsEnabled) return@postToVoiceThread
            machine.onSample(sample).forEach { speakLocked(settings, it.phrase) }
        }
    }

    fun speakPhrase(settings: AppSettings, phrase: String) {
        postToVoiceThread {
            lastSettings = settings
            if (!settings.voiceAlertsEnabled) return@postToVoiceThread
            speakLocked(settings, phrase)
        }
    }

    fun speakPerson(settings: AppSettings, dutch: Boolean) {
        postToVoiceThread {
            lastSettings = settings
            if (!settings.voiceAlertsEnabled || !settings.hitBoxPersonAlert) return@postToVoiceThread
            speakLocked(settings, if (dutch) "Persoon in beeld" else "Person detected")
        }
    }

    fun test(settings: AppSettings, dutch: Boolean) {
        postToVoiceThread {
            lastSettings = settings
            if (retriesExhausted) resetRetryBudgetLocked()
            speakLocked(settings, testPhrase(dutch))
        }
    }

    suspend fun testAwait(settings: AppSettings, dutch: Boolean): String {
        lastSettings = settings
        onVoiceThread {
            if (retriesExhausted) resetRetryBudgetLocked()
        }
        val ready = awaitReady()
        if (ready) {
            onVoiceThread {
                speakLocked(settings, testPhrase(dutch))
            }
        }
        return statusMessage(dutch)
    }

    suspend fun availableVoices(dutch: Boolean): List<VoiceCandidate> {
        awaitReady()
        return onVoiceThread { readVoicesLocked(dutch) }
    }

    fun statusMessage(dutch: Boolean): String {
        return if (state == VoiceEngineState.Ready) {
            if (dutch) {
                "Spraak klaar: $cachedEnginePackage, $cachedVoiceCount stemmen"
            } else {
                "Voice ready: $cachedEnginePackage, $cachedVoiceCount voices"
            }
        } else {
            val reason = lastError ?: state.name
            if (dutch) {
                "Stem niet beschikbaar: $reason"
            } else {
                "Voice unavailable: $reason"
            }
        }
    }

    fun diagnosticsLine(): String {
        val language = lastLanguageResult?.toString() ?: "—"
        val fallback = if (languageFallbackUsed) " fallback=default" else ""
        val error = lastError ?: "—"
        val onInit = lastOnInitStatus?.toString() ?: "—"
        return "voice: engine=$cachedEnginePackage init=${state.name} onInit=$onInit language=$language$fallback voices=$cachedVoiceCount lastError=$error"
    }

    fun resetSession() {
        postToVoiceThread { machine.reset() }
    }

    fun shutdown() {
        runOnVoiceSync {
            abandonFocusLocked()
            teardownEngineLocked()
            pendingPhrase = null
            pendingSettings = null
            completeWaitersLocked(false)
            state = VoiceEngineState.Idle
            cachedVoiceCount = 0
        }
    }

    private suspend fun awaitReady(timeoutMs: Long = INIT_TIMEOUT_MS): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        onVoiceThread {
            maybeRetryLocked()
            when (state) {
                VoiceEngineState.Ready -> deferred.complete(true)
                VoiceEngineState.Failed -> deferred.complete(false)
                else -> {
                    ensureEngineLocked()
                    when (state) {
                        VoiceEngineState.Ready -> deferred.complete(true)
                        VoiceEngineState.Failed -> deferred.complete(false)
                        else -> waiters += deferred
                    }
                }
            }
        }
        val result = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (result == null) {
            onVoiceThread {
                waiters.remove(deferred)
                if (state != VoiceEngineState.Ready) {
                    lastError = lastError ?: "init timeout"
                }
            }
            return state == VoiceEngineState.Ready
        }
        return result
    }

    private fun speakLocked(settings: AppSettings, phrase: String) {
        lastSettings = settings
        maybeRetryLocked()
        ensureEngineLocked()
        when (state) {
            VoiceEngineState.Failed -> return
            VoiceEngineState.Ready -> speakNowLocked(settings, phrase)
            VoiceEngineState.Idle, VoiceEngineState.Initializing -> {
                if (pendingPhrase == null || isCriticalPhrase(phrase) || !isCriticalPhrase(pendingPhrase!!)) {
                    pendingPhrase = phrase
                    pendingSettings = settings
                }
            }
        }
    }

    private fun speakNowLocked(settings: AppSettings, phrase: String) {
        val current = engine ?: return
        applyVoiceLocked(settings)
        audioFocus.requestDuck()
        val volume = settings.voiceVolumePct.coerceIn(0, 100) / 100f
        val utteranceId = "xiro-voice-${clock()}-${phrase.hashCode()}"
        val started = current.speak(phrase, utteranceId, volume)
        if (!started) {
            lastError = "speak failed"
            abandonFocusLocked()
        }
    }

    private fun ensureEngineLocked() {
        if (state == VoiceEngineState.Ready || state == VoiceEngineState.Initializing) return
        if (state == VoiceEngineState.Failed) return
        state = VoiceEngineState.Initializing
        lastError = null
        languageFallbackUsed = false
        val created = runCatching { engineFactory.create() }.getOrElse { error ->
            markFailedLocked(error.message ?: "engine create failed")
            return
        }
        engine = created
        cachedEnginePackage = created.enginePackage ?: "—"
        val started = runCatching {
            created.initialize { success ->
                lastOnInitStatus = created.lastInitStatus ?: if (success) 0 else -1
                postToVoiceThread { onEngineInitLocked(created, success) }
            }
            true
        }.getOrElse { error ->
            markFailedLocked(error.message ?: "init failed")
            false
        }
        if (!started) return
        cachedEnginePackage = created.enginePackage ?: cachedEnginePackage
    }

    private fun onEngineInitLocked(created: VoiceTtsEngine, success: Boolean) {
        if (engine !== created) return
        if (!success) {
            lastOnInitStatus = created.lastInitStatus ?: lastOnInitStatus ?: -1
            markFailedLocked("init failed")
            pendingPhrase = null
            pendingSettings = null
            completeWaitersLocked(false)
            return
        }
        state = VoiceEngineState.Ready
        lastError = null
        cachedEnginePackage = created.enginePackage ?: cachedEnginePackage
        created.setSpeechAudioAttributes(speechAttributes())
        created.setProgressListener(object : VoiceUtteranceListener {
            override fun onDone(utteranceId: String) {
                postToVoiceThread { abandonFocusLocked() }
            }

            override fun onError(utteranceId: String) {
                postToVoiceThread {
                    lastError = lastError ?: "utterance error"
                    abandonFocusLocked()
                }
            }
        })
        lastSettings?.let { applyVoiceLocked(it) }
        cachedVoiceCount = created.voices().size
        completeWaitersLocked(true)
        val phrase = pendingPhrase
        val settings = pendingSettings ?: lastSettings
        pendingPhrase = null
        pendingSettings = null
        if (phrase != null && settings != null) {
            speakNowLocked(settings, phrase)
        }
    }

    private fun maybeRetryLocked() {
        if (state != VoiceEngineState.Failed) return
        if (retriesExhausted || initFailCount >= MAX_INIT_ATTEMPTS) {
            retriesExhausted = true
            return
        }
        val backoff = RETRY_BACKOFF_MS * (1L shl (initFailCount - 1).coerceAtLeast(0))
        if (clock() - lastFailedAtMs < backoff) return
        teardownEngineLocked()
        state = VoiceEngineState.Idle
        lastError = null
    }

    private fun markFailedLocked(reason: String) {
        state = VoiceEngineState.Failed
        lastFailedAtMs = clock()
        lastError = reason
        cachedVoiceCount = 0
        initFailCount += 1
        if (initFailCount >= MAX_INIT_ATTEMPTS) retriesExhausted = true
        teardownEngineLocked()
    }

    private fun resetRetryBudgetLocked() {
        retriesExhausted = false
        initFailCount = 0
        if (state == VoiceEngineState.Failed) {
            lastFailedAtMs = 0L
        }
    }

    private fun applyVoiceLocked(settings: AppSettings) {
        val current = engine ?: return
        val dutch = nl.xiro.xplorerv.data.UiLanguage.dutch
        val wanted = VoiceSelector.localeFor(dutch)
        val languageResult = current.setLanguage(wanted)
        lastLanguageResult = languageResult
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED ||
            languageResult < 0
        ) {
            languageFallbackUsed = true
            val fallback = Locale.getDefault()
            val fallbackResult = current.setLanguage(fallback)
            if (fallbackResult < 0) {
                lastError = "language missing, using engine default"
            }
        }
        val voices = current.voices()
        cachedVoiceCount = voices.size
        val picked = VoiceSelector.pick(voices, wanted, settings.voiceName.takeIf { it.isNotBlank() })
        if (picked != null) {
            current.setVoiceByName(picked.name)
        }
        current.setSpeechRate(settings.voiceSpeechRate.coerceIn(0.6f, 1.3f))
        current.setPitch(0.96f)
    }

    private fun readVoicesLocked(dutch: Boolean): List<VoiceCandidate> {
        val current = engine ?: return emptyList()
        if (state != VoiceEngineState.Ready) return emptyList()
        val wanted = VoiceSelector.localeFor(dutch)
        val all = current.voices()
        cachedVoiceCount = all.size
        val filtered = all.filter { voice ->
            voice.locale.language.equals(wanted.language, ignoreCase = true) ||
                voice.locale.language.equals(Locale.getDefault().language, ignoreCase = true)
        }
        val pool = filtered.ifEmpty { all }
        return pool.sortedByDescending { VoiceSelector.score(it, wanted) }
    }

    private fun teardownEngineLocked() {
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
    }

    private fun abandonFocusLocked() {
        runCatching { audioFocus.abandon() }
    }

    private fun completeWaitersLocked(ok: Boolean) {
        val copy = waiters.toList()
        waiters.clear()
        copy.forEach { waiter ->
            if (!waiter.isCompleted) waiter.complete(ok)
        }
    }

    private fun testPhrase(dutch: Boolean): String {
        return if (dutch) "Spraakmelding test. Verbinding hersteld." else "Voice alert test. Connection restored."
    }

    private fun isVoiceThread(): Boolean = Looper.myLooper() == mainHandler.looper

    private fun postToVoiceThread(block: () -> Unit) {
        if (isVoiceThread()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private suspend fun <T> onVoiceThread(block: () -> T): T {
        if (isVoiceThread()) return block()
        return suspendCancellableCoroutine { continuation ->
            mainHandler.post {
                try {
                    continuation.resume(block())
                } catch (error: Throwable) {
                    continuation.resumeWithException(error)
                }
            }
        }
    }

    private fun runOnVoiceSync(block: () -> Unit) {
        if (isVoiceThread()) {
            block()
            return
        }
        val done = CountDownLatch(1)
        mainHandler.post {
            try {
                block()
            } finally {
                done.countDown()
            }
        }
        done.await(2, TimeUnit.SECONDS)
    }

    companion object {
        const val INIT_TIMEOUT_MS = 5_000L
        const val RETRY_BACKOFF_MS = 10_000L
        const val MAX_INIT_ATTEMPTS = 4

        fun isCriticalPhrase(phrase: String): Boolean {
            return phrase.contains("kritiek", ignoreCase = true) ||
                phrase.contains("critical", ignoreCase = true)
        }

        fun speechAttributes(): AudioAttributes {
            return AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }
    }
}
