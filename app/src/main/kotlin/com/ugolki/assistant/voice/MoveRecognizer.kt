package com.ugolki.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer as AndroidSpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * Обёртка над системным SpeechRecognizer (push-to-talk, ru-RU).
 * Реализует [VoiceRecognizer] и колбукирует результаты в ViewModel.
 */
class MoveRecognizer private constructor(
    private val context: Context,
    private val recognizer: AndroidSpeechRecognizer,
    private val listener: RecognitionListenerAdapter,
) : VoiceRecognizer {

    override val isAvailable: Boolean
        get() = AndroidSpeechRecognizer.isRecognitionAvailable(context)

    override fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("ru", "RU"))
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        recognizer.startListening(intent)
    }

    override fun stopListening() {
        recognizer.stopListening()
    }

    override fun cancel() {
        recognizer.cancel()
    }

    fun setResultsCallback(callback: (List<String>) -> Unit) {
        listener.onResultsCallback = callback
    }

    fun setErrorCallback(callback: (Int) -> Unit) {
        listener.onErrorCallback = callback
    }

    companion object {
        fun create(context: Context): MoveRecognizer {
            val recognizer = AndroidSpeechRecognizer.createSpeechRecognizer(context)
            val listener = RecognitionListenerAdapter()
            recognizer.setRecognitionListener(listener)
            return MoveRecognizer(context, recognizer, listener)
        }
    }

    private class RecognitionListenerAdapter : RecognitionListener {
        var onResultsCallback: ((List<String>) -> Unit)? = null
        var onErrorCallback: ((Int) -> Unit)? = null

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
            if (matches != null && matches.isNotEmpty()) {
                onResultsCallback?.invoke(matches)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onError(error: Int) {
            Log.w("UgolkiVoice", "SpeechRecognizer error: $error")
            onErrorCallback?.invoke(error)
        }
    }
}
