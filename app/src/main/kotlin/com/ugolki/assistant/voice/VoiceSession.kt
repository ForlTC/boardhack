package com.ugolki.assistant.voice

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Процессный канал от кнопки уведомления к активной ViewModel. */
object VoiceSession {
    private val _stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val stopRequests: SharedFlow<Unit> = _stopRequests.asSharedFlow()

    fun requestStop() {
        _stopRequests.tryEmit(Unit)
    }
}
