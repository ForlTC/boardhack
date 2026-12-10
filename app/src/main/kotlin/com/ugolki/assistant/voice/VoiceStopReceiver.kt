package com.ugolki.assistant.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Кнопка «Выключить» в уведомлении: гасит и сервис, и флаг микрофона в UI. */
class VoiceStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        VoiceSession.requestStop()
        VoiceForegroundService.stop(context)
    }
}
