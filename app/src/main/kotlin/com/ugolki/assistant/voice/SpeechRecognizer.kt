package com.ugolki.assistant.voice

/**
 * Граница между ViewModel и Android SpeechRecognizer. Реализация —
 * voice/MoveRecognizer.kt.
 */
interface SpeechRecognizer {
    /** Доступен ли системный распознаватель с русским языком. */
    val isAvailable: Boolean
    /** Начать прослушивание (push-to-talk). */
    fun startListening()
    /** Остановить прослушивание. */
    fun stopListening()
    /** Отменить текущее прослушивание. */
    fun cancel()
}
