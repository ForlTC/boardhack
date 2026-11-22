package com.ugolki.assistant.voice

/**
 * Граница между ViewModel и Android распознаванием речи.
 * Имя отлично от android.speech.SpeechRecognizer, чтобы не было конфликта.
 */
interface VoiceRecognizer {
    /** Доступен ли системный распознаватель с русским языком. */
    val isAvailable: Boolean
    /** Начать прослушивание (push-to-talk). */
    fun startListening()
    /** Остановить прослушивание. */
    fun stopListening()
    /** Отменить текущее прослушивание. */
    fun cancel()
}
