package com.ugolki.assistant.voice

/**
 * Управление foreground service из ViewModel без зависимости от Android.
 * Реализация в MainActivity решает, когда запуск сервиса разрешён системой.
 */
interface VoiceServiceController {
    fun start()
    fun stop()
}
