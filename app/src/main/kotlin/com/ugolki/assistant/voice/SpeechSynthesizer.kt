package com.ugolki.assistant.voice

import com.ugolki.assistant.i18n.AppLanguage

/**
 * Граница между ViewModel и Android TTS. Реализация — voice/SpeechOutput.kt.
 */
interface SpeechSynthesizer {
    /**
     * Озвучить текст (только в наушник, если гарнитура подключена).
     * [onDone] вызывается, когда фраза договорена (или её нечем было
     * произнести) — по нему ViewModel возобновляет слушание.
     */
    fun speak(text: String, onDone: (() -> Unit)? = null)
    /** Есть ли подключённая wired/BT гарнитура. */
    val isHeadsetConnected: Boolean
    /** Вкл/выкл озвучивания (пользовательский переключатель). */
    var isEnabled: Boolean
    /** Разрешено ли говорить в динамик телефона без наушников (настройка). */
    var speakWithoutHeadset: Boolean
    /** Скорость речи: 0.5f (медленно) … 2.0f (быстро). */
    var speechRate: Float
    /** Громкость фразы: 0.0f … 1.0f относительно системной громкости. */
    var volume: Float
    /** Короткая вибрация: сигнал слепого ввода (принято/ошибка/ход применён). */
    fun vibrateShort()
    /** Двойная короткая вибрация: ошибка ввода / нелегальный ход. */
    fun vibrateDouble()
    /** Язык синтеза речи (русский или английский). */
    fun setLanguage(language: AppLanguage) {}
    fun shutdown()
}
