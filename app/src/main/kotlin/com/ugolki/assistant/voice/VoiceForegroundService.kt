package com.ugolki.assistant.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.ugolki.assistant.MainActivity
import com.ugolki.assistant.i18n.AppStrings

/**
 * Держит голосовую сессию живой, когда активность свёрнута или экран погас.
 * Сама игра и распознавание остаются в GameViewModel: сервис только даёт
 * процессу foreground-priority, доступ к микрофону и не даёт CPU уснуть.
 */
class VoiceForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Ugolki:VoiceSession",
        ).apply { setReferenceCounted(false) }
    }

    @SuppressLint("WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isRunning = true
            // Wake lock живёт ровно столько же, сколько сервис, и всегда
            // освобождается в onDestroy (а также при смерти процесса).
            wakeLock?.takeIf { !it.isHeld }?.acquire()
            Log.i(TAG, "Голосовой foreground service запущен")
        } catch (error: Exception) {
            // На новых Android запуск из фона запрещён. Не оставляем сервис
            // полузапущенным; MainActivity повторит запуск из onStart.
            Log.e(TAG, "Не удалось запустить голосовой сервис", error)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        wakeLock = null
        Log.i(TAG, "Голосовой foreground service остановлен")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val s = AppStrings(language)
        val channel = NotificationChannel(
            CHANNEL_ID,
            s.t("Голосовой ввод", "Voice input"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = s.t(
                "Постоянное прослушивание ходов соперника",
                "Continuous listening for opponent moves",
            )
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val s = AppStrings(language)
        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopVoice = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, VoiceStopReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(s.t("Голосовой ввод", "Voice input"))
            .setContentText(s.t("Слушаю ход соперника", "Listening for the opponent's move"))
            // Не ongoing: уведомление можно смахнуть, сервис и микрофон при
            // этом продолжают работать. Без звука и времени — максимально тихо.
            .setShowWhen(false)
            .setSound(null)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(openApp)
            .addAction(
                android.R.drawable.ic_media_pause,
                s.t("Выключить", "Turn off"),
                stopVoice,
            )
            .build()
    }

    companion object {
        private const val TAG = "UgolkiService"
        private const val CHANNEL_ID = "voice_session"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "com.ugolki.assistant.voice.START"
        private const val ACTION_STOP = "com.ugolki.assistant.voice.STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        /** Язык уведомления; выставляется из MainActivity при смене языка. */
        @Volatile
        var language: com.ugolki.assistant.i18n.AppLanguage =
            com.ugolki.assistant.i18n.AppLanguage.RU

        fun start(context: Context) {
            if (isRunning) return
            val appContext = context.applicationContext
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, VoiceForegroundService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            // stopService разрешён и из фона, в отличие от повторного startService.
            // Вызываем всегда: флаг isRunning может ещё не успеть выставиться,
            // а лишний stopService для незапущенного сервиса безопасен.
            context.applicationContext.stopService(
                Intent(context.applicationContext, VoiceForegroundService::class.java),
            )
        }
    }
}
