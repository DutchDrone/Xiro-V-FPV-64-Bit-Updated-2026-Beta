package nl.xiro.xplorerv.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import nl.xiro.xplorerv.data.AppSettings
import java.util.Locale

/**
 * Lifecycle-safe on-device TTS. Lazy init, never required for Options scrolling.
 * Missing engine or voices fail closed without crashing.
 */
class FlightVoiceAlerts(context: Context) {
    private val appContext = context.applicationContext
    private val machine = VoiceAlertMachine()
    private var tts: TextToSpeech? = null
    private var ready = false
    private var initFailed = false
    private var pending: String? = null
    private var lastSettings: AppSettings? = null

    fun onSample(settings: AppSettings, sample: VoiceAlertSample) {
        lastSettings = settings
        if (!settings.voiceAlertsEnabled) return
        val phrases = machine.onSample(sample)
        phrases.forEach { speak(settings, it.phrase) }
    }

    fun speakPerson(settings: AppSettings, dutch: Boolean) {
        lastSettings = settings
        speak(settings, if (dutch) "Persoon in beeld" else "Person detected")
    }

    fun test(settings: AppSettings, dutch: Boolean) {
        lastSettings = settings
        val phrase = if (dutch) "Spraakmelding test. Verbinding hersteld." else "Voice alert test. Connection restored."
        speak(settings, phrase)
    }

    fun availableVoices(dutch: Boolean): List<VoiceCandidate> {
        return runCatching {
            ensureEngine()
            val engine = tts ?: return emptyList()
            val wanted = VoiceSelector.localeFor(dutch)
            engine.voices.orEmpty()
                .filter { voice ->
                    voice.locale.language.equals(wanted.language, ignoreCase = true) ||
                        voice.locale.language.equals(Locale.getDefault().language, ignoreCase = true)
                }
                .map { it.toCandidate() }
                .sortedByDescending { VoiceSelector.score(it, wanted) }
        }.getOrDefault(emptyList())
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
        pending = null
    }

    private fun speak(settings: AppSettings, phrase: String) {
        runCatching {
            ensureEngine()
            if (initFailed) return
            if (!ready) {
                pending = phrase
                return
            }
            applyVoice(settings)
            requestDuck()
            val volume = (settings.voiceVolumePct.coerceIn(0, 100) / 100f)
            val params = android.os.Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
            }
            tts?.speak(phrase, TextToSpeech.QUEUE_ADD, params, "xiro-voice-${System.currentTimeMillis()}")
        }
    }

    private fun ensureEngine() {
        if (tts != null || initFailed) return
        tts = TextToSpeech(appContext) { status ->
            runCatching {
                if (status != TextToSpeech.SUCCESS) {
                    initFailed = true
                    ready = false
                    return@TextToSpeech
                }
                ready = true
                lastSettings?.let { applyVoice(it) }
                pending?.let { phrase ->
                    pending = null
                    lastSettings?.let { speak(it, phrase) }
                }
            }
        }
        tts?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
    }

    private fun applyVoice(settings: AppSettings) {
        val engine = tts ?: return
        val dutch = nl.xiro.xplorerv.data.UiLanguage.dutch
        val wanted = VoiceSelector.localeFor(dutch)
        runCatching { engine.language = wanted }
        val voices = engine.voices.orEmpty().map { it.toCandidate() }
        val picked = VoiceSelector.pick(voices, wanted, settings.voiceName.takeIf { it.isNotBlank() })
        if (picked != null) {
            engine.voices?.firstOrNull { it.name == picked.name }?.let { engine.voice = it }
        }
        engine.setSpeechRate(settings.voiceSpeechRate.coerceIn(0.6f, 1.3f))
        engine.setPitch(0.96f)
    }

    private fun requestDuck() {
        runCatching {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= 26) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .build()
                audio.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audio.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
            }
        }
    }

    private fun Voice.toCandidate(): VoiceCandidate = VoiceCandidate(
        name = name,
        locale = locale,
        networkRequired = isNetworkConnectionRequired,
        features = features ?: emptySet(),
        quality = quality,
    )
}
