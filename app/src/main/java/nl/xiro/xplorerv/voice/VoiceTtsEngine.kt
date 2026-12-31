package nl.xiro.xplorerv.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

fun interface VoiceTtsEngineFactory {
    fun create(): VoiceTtsEngine
}

interface VoiceUtteranceListener {
    fun onDone(utteranceId: String)
    fun onError(utteranceId: String)
}

interface VoiceTtsEngine {
    val enginePackage: String?
    val lastInitStatus: Int?
        get() = null
    fun initialize(onReady: (success: Boolean) -> Unit)
    fun voices(): List<VoiceCandidate>
    fun setLanguage(locale: Locale): Int
    fun setVoiceByName(name: String): Boolean
    fun setSpeechRate(rate: Float)
    fun setPitch(pitch: Float)
    fun setSpeechAudioAttributes(attributes: AudioAttributes)
    fun speak(text: String, utteranceId: String, volume: Float): Boolean
    fun setProgressListener(listener: VoiceUtteranceListener?)
    fun stop()
    fun shutdown()
}

interface VoiceAudioFocus {
    fun requestDuck()
    fun abandon()
}

class AndroidVoiceTtsEngineFactory(
    private val context: Context,
) : VoiceTtsEngineFactory {
    override fun create(): VoiceTtsEngine = AndroidVoiceTtsEngine(context.applicationContext)
}

class AndroidVoiceTtsEngine(
    context: Context,
) : VoiceTtsEngine {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    @Volatile
    override var lastInitStatus: Int? = null
        private set

    override val enginePackage: String?
        get() = runCatching { tts?.defaultEngine }.getOrNull()

    override fun initialize(onReady: (success: Boolean) -> Unit) {
        tts = TextToSpeech(appContext) { status ->
            lastInitStatus = status
            ready = status == TextToSpeech.SUCCESS
            onReady(ready)
        }
    }

    override fun voices(): List<VoiceCandidate> {
        if (!ready) return emptyList()
        return runCatching {
            tts?.voices.orEmpty().map { it.toCandidate() }
        }.getOrDefault(emptyList())
    }

    override fun setLanguage(locale: Locale): Int {
        return runCatching { tts?.setLanguage(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED }
            .getOrDefault(TextToSpeech.ERROR)
    }

    override fun setVoiceByName(name: String): Boolean {
        val engine = tts ?: return false
        val match = runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() ?: return false
        return runCatching { engine.voice = match; true }.getOrDefault(false)
    }

    override fun setSpeechRate(rate: Float) {
        runCatching { tts?.setSpeechRate(rate) }
    }

    override fun setPitch(pitch: Float) {
        runCatching { tts?.setPitch(pitch) }
    }

    override fun setSpeechAudioAttributes(attributes: AudioAttributes) {
        runCatching { tts?.setAudioAttributes(attributes) }
    }

    override fun speak(text: String, utteranceId: String, volume: Float): Boolean {
        val engine = tts ?: return false
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
        }
        val result = runCatching {
            engine.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        return result == TextToSpeech.SUCCESS
    }

    override fun setProgressListener(listener: VoiceUtteranceListener?) {
        val engine = tts ?: return
        if (listener == null) {
            engine.setOnUtteranceProgressListener(null)
            return
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                listener.onDone(utteranceId.orEmpty())
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                listener.onError(utteranceId.orEmpty())
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                listener.onError(utteranceId.orEmpty())
            }
        })
    }

    override fun stop() {
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }

    private fun Voice.toCandidate(): VoiceCandidate = VoiceCandidate(
        name = name,
        locale = locale,
        networkRequired = isNetworkConnectionRequired,
        features = features ?: emptySet(),
        quality = quality,
    )
}

class AndroidVoiceAudioFocus(
    context: Context,
) : VoiceAudioFocus {
    private val appContext = context.applicationContext
    private var request: AudioFocusRequest? = null

    override fun requestDuck() {
        runCatching {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            abandon()
            val built = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(FlightVoiceAlerts.speechAttributes())
                .build()
            request = built
            audio.requestAudioFocus(built)
        }
    }

    override fun abandon() {
        runCatching {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val held = request ?: return
            audio.abandonAudioFocusRequest(held)
        }
        request = null
    }
}
