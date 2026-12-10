package com.ugolki.assistant.voice

import com.ugolki.assistant.i18n.AppLanguage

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
    /** Пересоздать системный распознаватель после ERROR_CLIENT. */
    fun recreate()
    /** Окончательно освободить системный распознаватель. */
    fun destroy()
    /** Язык распознавания; следующее прослушивание пойдёт на нём. */
    fun setLanguage(language: AppLanguage) {}
}
