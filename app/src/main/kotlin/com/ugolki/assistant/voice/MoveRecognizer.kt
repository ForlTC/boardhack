package com.ugolki.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer as AndroidSpeechRecognizer
import android.util.Log
import com.ugolki.assistant.i18n.AppLanguage
import java.util.Locale

/**
 * Обёртка над системным SpeechRecognizer (непрерывный ввод, ru-RU или en-US).
 * Android-коды ошибок превращаются в [VoiceError] уже на этой границе.
 *
 * SpeechRecognizer по контракту Android можно вызывать только с главного
 * потока, а колбэк TTS приходит на служебном. Поэтому все обращения к
 * распознавателю маршалируются на main looper: иначе после озвучки хода
 * startListening() молча терялся и микрофон больше не включался.
 */
class MoveRecognizer private constructor(
    context: Context,
    private var recognizer: AndroidSpeechRecognizer,
    private val listener: RecognitionListenerAdapter,
) : VoiceRecognizer {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var destroyed = false

    /** Язык распознавания; меняется из настроек. */
    @Volatile
    private var language: AppLanguage = AppLanguage.RU

    override fun setLanguage(language: AppLanguage) {
        this.language = language
    }

    private fun recognitionLocale(): Locale = when (language) {
        AppLanguage.RU -> Locale("ru", "RU")
        AppLanguage.EN -> Locale("en", "US")
    }

    override val isAvailable: Boolean
        get() = !destroyed && AndroidSpeechRecognizer.isRecognitionAvailable(appContext)

    /** Выполняет блок на главном потоке (сразу, если уже на нём). */
    private fun onMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    override fun startListening() {
        onMainThread {
            if (destroyed) return@onMainThread
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognitionLocale())
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            }
            try {
                recognizer.startListening(intent)
            } catch (error: Exception) {
                // Если сервис распознавания отвалился, не роняем приложение:
                // ViewModel повторит попытку по таймеру.
                Log.e(TAG, "startListening не удался", error)
            }
        }
    }

    override fun stopListening() {
        onMainThread {
            if (destroyed) return@onMainThread
            try {
                recognizer.stopListening()
            } catch (error: Exception) {
                Log.w(TAG, "stopListening не удался", error)
            }
        }
    }

    override fun cancel() {
        onMainThread {
            if (destroyed) return@onMainThread
            try {
                recognizer.cancel()
            } catch (error: Exception) {
                Log.w(TAG, "cancel не удался", error)
            }
        }
    }

    override fun recreate() {
        onMainThread {
            if (destroyed) return@onMainThread
            try {
                recognizer.destroy()
                recognizer = newRecognizer()
                Log.i(TAG, "SpeechRecognizer пересоздан после клиентской ошибки")
            } catch (error: Exception) {
                Log.e(TAG, "Не удалось пересоздать SpeechRecognizer", error)
            }
        }
    }

    override fun destroy() {
        if (destroyed) return
        // Флаг ставим сразу: новые startListening после destroy не нужны.
        destroyed = true
        onMainThread {
            recognizer.destroy()
        }
        listener.onResultsCallback = null
        listener.onErrorCallback = null
    }

    fun setResultsCallback(callback: (VoiceRecognition) -> Unit) {
        listener.onResultsCallback = callback
    }

    fun setErrorCallback(callback: (VoiceError) -> Unit) {
        listener.onErrorCallback = callback
    }

    private fun newRecognizer(): AndroidSpeechRecognizer =
        AndroidSpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(listener)
        }

    companion object {
        private const val TAG = "UgolkiVoice"

        fun create(context: Context): MoveRecognizer {
            val appContext = context.applicationContext
            val recognizer = AndroidSpeechRecognizer.createSpeechRecognizer(appContext)
            val listener = RecognitionListenerAdapter()
            recognizer.setRecognitionListener(listener)
            return MoveRecognizer(appContext, recognizer, listener)
        }
    }

    private class RecognitionListenerAdapter : RecognitionListener {
        var onResultsCallback: ((VoiceRecognition) -> Unit)? = null
        var onErrorCallback: ((VoiceError) -> Unit)? = null

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onPartialResults(partialResults: Bundle?) {}

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(AndroidSpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) {
                onResultsCallback?.invoke(VoiceRecognition(matches.toList()))
            }
        }

        override fun onError(error: Int) {
            val mapped = mapError(error)
            Log.w(TAG, "SpeechRecognizer error: $error ($mapped)")
            onErrorCallback?.invoke(mapped)
        }

        private fun mapError(error: Int): VoiceError = when (error) {
            AndroidSpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.PERMISSION
            AndroidSpeechRecognizer.ERROR_RECOGNIZER_BUSY -> VoiceError.BUSY
            AndroidSpeechRecognizer.ERROR_CLIENT -> VoiceError.CLIENT
            AndroidSpeechRecognizer.ERROR_AUDIO -> VoiceError.AUDIO
            AndroidSpeechRecognizer.ERROR_NETWORK,
            AndroidSpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            -> VoiceError.NETWORK
            AndroidSpeechRecognizer.ERROR_SERVER,
            AndroidSpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            -> VoiceError.SERVER
            AndroidSpeechRecognizer.ERROR_NO_MATCH -> VoiceError.NO_MATCH
            AndroidSpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.SPEECH_TIMEOUT
            AndroidSpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> VoiceError.TOO_MANY_REQUESTS
            else -> VoiceError.UNKNOWN
        }
    }
}
