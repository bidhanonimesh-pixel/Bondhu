package com.bondhu.agent.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class VoiceInfo(
    val name: String,
    val locale: String,
    val isBangla: Boolean,
    val requiresNetwork: Boolean,
    val quality: Int
)

enum class BanglaVoiceStatus { UNKNOWN, AVAILABLE, MISSING }

data class TtsState(
    val ready: Boolean = false,
    val engine: String? = null,
    val error: String? = null,
    val voices: List<VoiceInfo> = emptyList(),
    val banglaStatus: BanglaVoiceStatus = BanglaVoiceStatus.UNKNOWN,
    val speaking: Boolean = false
)

/** Text to speech with pitch, rate and voice choice. Reports real device state only. */
class TtsController(context: Context) {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state

    private var engine: TextToSpeech? = null
    private var started = false

    fun ensureStarted() {
        if (started) return
        started = true
        engine = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = engine
                if (tts == null) {
                    _state.value = TtsState(error = "The speech engine could not be created.")
                    return@TextToSpeech
                }
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.value = _state.value.copy(speaking = true)
                    }

                    override fun onDone(utteranceId: String?) {
                        _state.value = _state.value.copy(speaking = false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(speaking = false)
                    }
                })
                val voices = runCatching { tts.voices?.map { it.toInfo() } ?: emptyList() }
                    .getOrDefault(emptyList())
                val banglaAvailable = runCatching {
                    tts.isLanguageAvailable(Locale("bn", "BD")) >= TextToSpeech.LANG_AVAILABLE
                }.getOrDefault(false)
                _state.value = TtsState(
                    ready = true,
                    engine = runCatching { tts.defaultEngine }.getOrNull(),
                    error = null,
                    voices = voices.sortedBy { it.locale },
                    banglaStatus = if (banglaAvailable) BanglaVoiceStatus.AVAILABLE else BanglaVoiceStatus.MISSING
                )
            } else {
                _state.value = TtsState(
                    ready = false,
                    error = "The device speech engine failed to start (status $status). Text to speech will not work."
                )
            }
        }
    }

    private fun android.speech.tts.Voice.toInfo(): VoiceInfo {
        val bangla = locale.language == "bn"
        return VoiceInfo(
            name = name,
            locale = locale.toLanguageTag(),
            isBangla = bangla,
            requiresNetwork = isNetworkConnectionRequired,
            quality = quality
        )
    }

    private fun looksBangla(text: String): Boolean =
        text.any { it.code in 0x0980..0x09FF }

    fun speak(text: String, pitch: Float, rate: Float, voiceName: String) {
        ensureStarted()
        val tts = engine
        val current = _state.value
        if (tts == null) {
            _state.value = current.copy(error = "The speech engine is not ready yet.")
            return
        }
        if (!current.ready) {
            _state.value = current.copy(error = current.error ?: "The speech engine is not ready yet.")
            return
        }
        val bangla = looksBangla(text)
        val chosenLocale = if (bangla) Locale("bn", "BD") else null
        if (chosenLocale != null) {
            val available = runCatching { tts.isLanguageAvailable(chosenLocale) }.getOrDefault(-1)
            if (available < TextToSpeech.LANG_AVAILABLE) {
                _state.value = current.copy(
                    error = "No Bangla voice is installed, so this reply is spoken with the current voice."
                )
            } else {
                runCatching { tts.setLanguage(chosenLocale) }
            }
        }
        if (voiceName.isNotBlank()) {
            val voice = runCatching { tts.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
            if (voice != null) runCatching { tts.voice = voice }
        }
        tts.setPitch(pitch.coerceIn(0.5f, 2.0f))
        tts.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        val params = Bundle()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "bondhu-${System.currentTimeMillis()}")
    }

    fun stop() {
        engine?.stop()
        _state.value = _state.value.copy(speaking = false)
    }

    fun speakSample(pitch: Float, rate: Float, voiceName: String, bangla: Boolean) {
        val sample = if (bangla) "হ্যালো, আমি বন্ধু। তোমার সাথে কথা বলতে ভালো লাগছে।" else "Hello, I am Bondhu. It is good to talk with you."
        speak(sample, pitch, rate, voiceName)
    }

    fun release() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        started = false
        _state.value = TtsState()
    }
}
