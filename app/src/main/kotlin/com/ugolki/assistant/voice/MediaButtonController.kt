package com.ugolki.assistant.voice

import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/**
 * Ловит кнопку play/pause (и кнопку СТОП) гарнитуры, когда активность
 * не в фокусе: экран погашен или приложение свёрнуто.
 *
 * `dispatchKeyEvent` в MainActivity видит эти клавиши только у видимого окна.
 * В фоне система рассылает media-кнопки активной [MediaSession], поэтому
 * сессия активна всё время, пока включён голосовой режим, а не только пока
 * микрофон слушает: иначе после первого выключения микрофона кнопка ушла бы
 * к плееру и включить микрофон обратно было бы нечем. Один и тот же ход
 * может прийти и из окна, и из сессии — [toggle] гасит повторы в пределах
 * [DEDUP_MS].
 *
 * Логи под тегом [TAG] показывают, что именно присылают наушники: по ним
 * подбираются коды клавиш для конкретной модели.
 */
class MediaButtonController(
    context: Context,
    private val onToggle: () -> Unit,
) {

    private var lastToggleAt = 0L

    private val session: MediaSession =
        MediaSession(context.applicationContext, "UgolkiVoice").apply {
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS)
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    @Suppress("DEPRECATION")
                    val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(
                        Intent.EXTRA_KEY_EVENT,
                    )
                    if (event == null) {
                        Log.i(TAG, "media button без KeyEvent")
                        return super.onMediaButtonEvent(mediaButtonIntent)
                    }
                    Log.i(
                        TAG,
                        "media key code=${event.keyCode} action=${event.action} " +
                            "repeat=${event.repeatCount}",
                    )
                    if (event.action == KeyEvent.ACTION_DOWN &&
                        event.repeatCount == 0 &&
                        isToggleKey(event.keyCode)
                    ) {
                        toggle()
                        return true
                    }
                    return super.onMediaButtonEvent(mediaButtonIntent)
                }

                // Bluetooth-гарнитура (AVRCP) может присылать не клавишу,
                // а команды play/pause напрямую.
                override fun onPlay() {
                    Log.i(TAG, "media onPlay")
                    toggle()
                }

                override fun onPause() {
                    Log.i(TAG, "media onPause")
                    toggle()
                }

                override fun onStop() {
                    Log.i(TAG, "media onStop")
                    toggle()
                }
            })
        }

    init {
        updatePlaybackState(listening = false)
    }

    /** Включает сессию, пока пользователь может управлять микрофоном. */
    fun setActive(active: Boolean) {
        if (session.isActive != active) Log.i(TAG, "media session active=$active")
        session.isActive = active
    }

    /** Отражает состояние микрофона в сессии (для индикатора гарнитуры). */
    fun setListening(listening: Boolean) {
        updatePlaybackState(listening)
    }

    /**
     * Единая точка переключения микрофона. Вызывается и из окна, и из
     * колбэков сессии; повтор в пределах [DEDUP_MS] игнорируется.
     */
    fun toggle() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastToggleAt < DEDUP_MS) {
            Log.i(TAG, "media toggle ignored (dedup)")
            return
        }
        lastToggleAt = now
        Log.i(TAG, "media toggle accepted")
        onToggle()
    }

    fun release() {
        session.isActive = false
        session.release()
    }

    private fun updatePlaybackState(listening: Boolean) {
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP,
                )
                .setState(
                    if (listening) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build(),
        )
    }

    private companion object {
        const val TAG = "UgolkiMedia"
        const val DEDUP_MS = 500L

        /**
         * Клавиши, которыми гарнитуры обычно управляют воспроизведением.
         * NEXT/PREVIOUS сюда не входят: на многих наушниках это переключение
         * трека двойным нажатием, и микрофон бы мигал зря.
         */
        fun isToggleKey(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            -> true
            else -> false
        }
    }
}
