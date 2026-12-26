package com.bondhu.agent.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Hold-to-talk speech input. Partial results go to the caller as they arrive.
 * Errors are the real Android error codes, written out in plain words.
 */
class SpeechController(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var onPartial: ((String) -> Unit)? = null
    private var onFinal: ((String) -> Unit)? = null
    private var onError: ((String) -> Unit)? = null
    private var partialBuffer = StringBuilder()

    val available: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(
        languageTag: String,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!available) {
            onError("This device has no speech recognition service.")
            return
        }
        if (listening) return
        this.onPartial = onPartial
        this.onFinal = onFinal
        this.onError = onError
        partialBuffer = StringBuilder()

        val engine = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { created ->
            created.setRecognitionListener(listener)
            recognizer = created
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            val tag = languageTag.ifBlank { Locale.getDefault().toLanguageTag() }
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
        }
        listening = true
        engine.startListening(intent)
    }

    fun stop() {
        if (!listening) return
        recognizer?.stopListening()
    }

    fun cancel() {
        listening = false
        recognizer?.cancel()
    }

    fun release() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            listening = false
            val text = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                SpeechRecognizer.ERROR_CLIENT -> "The speech service reported a client error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "The microphone permission is not granted."
                SpeechRecognizer.ERROR_NETWORK -> "Network error while recognising speech."
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout while recognising speech."
                SpeechRecognizer.ERROR_NO_MATCH -> "No speech was recognised."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy."
                SpeechRecognizer.ERROR_SERVER -> "The speech server returned an error."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was heard."
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                    "This speech service does not support the selected language."

                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                    "The selected language is not downloaded for this speech service."

                else -> "Speech recognition error code $error."
            }
            onError?.invoke(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isNotBlank()) {
                partialBuffer.append(if (partialBuffer.isEmpty()) text else " $text")
                onPartial?.invoke(partialBuffer.toString())
            }
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isNotBlank()) {
                onFinal?.invoke(text)
            } else {
                onError?.invoke("No speech was recognised.")
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
