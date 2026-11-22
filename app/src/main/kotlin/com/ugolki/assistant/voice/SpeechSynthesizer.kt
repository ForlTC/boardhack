package com.ugolki.assistant.voice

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
    /** Короткая вибрация: цифра слепого ввода принята. */
    fun vibrateShort()
    /** Двойная короткая вибрация: ошибка ввода / нелегальный ход. */
    fun vibrateDouble()
    /** Длинная вибрация: ход применён. */
    fun vibrateLong()
    fun shutdown()
}
