package com.ugolki.assistant.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.ugolki.assistant.i18n.AppLanguage
import java.util.Locale

/**
 * Обёртка над TextToSpeech: русская локаль, озвучивание в гарнитуру или
 * (если разрешено настройкой) в динамик телефона. У каждой фразы свой
 * utterance id и watchdog, поэтому поздний колбэк старой фразы не завершает
 * новую, а молчащий TTS-движок не блокирует очередь навсегда.
 *
 * Колбэки TextToSpeech приходят на binder-поток, поэтому всё состояние
 * (callbacks/timeouts/pending) и вызовы наружу выполняются только на главном
 * потоке. Иначе гонка с watchdog'ом могла терять onDone — и микрофон после
 * озвучки хода оставался выключенным.
 */
class SpeechOutput private constructor(
    private val tts: TextToSpeech,
    private val audioManager: AudioManager,
    private val vibrator: Vibrator?,
) : SpeechSynthesizer, TextToSpeech.OnInitListener {

    private data class PendingSpeech(val id: String, val text: String)

    /** Все поля ниже трогаем только на главном потоке. */
    private val handler = Handler(Looper.getMainLooper())
    private val callbacks = mutableMapOf<String, () -> Unit>()
    private val timeouts = mutableMapOf<String, Runnable>()
    private val pending = mutableListOf<PendingSpeech>()
    private var utteranceCounter = 0
    private var initFailed = false

    override var isEnabled: Boolean = true

    @Volatile
    override var speakWithoutHeadset: Boolean = false

    override var speechRate: Float = 1.0f
        set(value) {
            field = value
            tts.setSpeechRate(value.coerceIn(0.5f, 2.0f))
        }

    @Volatile
    override var volume: Float = 0.7f

    @Volatile
    private var isReady = false

    /** Язык синтеза; применяется сразу, если TTS уже готов. */
    @Volatile
    private var language: AppLanguage = AppLanguage.RU

    private fun ttsLocale(): Locale = when (language) {
        AppLanguage.RU -> Locale("ru", "RU")
        AppLanguage.EN -> Locale("en", "US")
    }

    override fun setLanguage(language: AppLanguage) {
        this.language = language
        handler.post {
            if (isReady) tts.setLanguage(ttsLocale())
        }
    }

    override val isHeadsetConnected: Boolean
        get() = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_HEARING_AID,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                -> true
                else -> false
            }
        }

    override fun speak(text: String, onDone: (() -> Unit)?) {
        val speakerAllowed = isHeadsetConnected || speakWithoutHeadset
        if (!isEnabled || initFailed || !speakerAllowed) {
            onDone?.invoke()
            return
        }

        val id = "UgolkiTTS-${utteranceCounter++}"
        if (onDone != null) callbacks[id] = onDone
        armWatchdog(id, text)

        if (!isReady) {
            // Пока TTS инициализируется, QUEUE_FLUSH моделируем сами: новая
            // фраза заменяет ожидающие, но их колбэки завершаются без звука.
            val previous = pending.toList()
            pending.clear()
            pending += PendingSpeech(id, text)
            previous.forEach { old ->
                handler.post { finishUtterance(old.id) }
            }
            return
        }
        startUtterance(id, text, TextToSpeech.QUEUE_FLUSH)
    }

    override fun onInit(status: Int) {
        // OnInitListener тоже может прийти не с главного потока.
        handler.post { handleInit(status) }
    }

    private fun handleInit(status: Int) {
        isReady = status == TextToSpeech.SUCCESS
        if (isReady) {
            val result = tts.setLanguage(ttsLocale())
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                isReady = false
            } else {
                tts.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            }
        }
        if (!isReady) {
            initFailed = true
            Log.e(TAG, "TTS не инициализировался: status=$status")
            val ids = callbacks.keys.toList()
            pending.clear()
            ids.forEach { finishUtterance(it) }
            return
        }

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                handler.post { finishUtterance(id) }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val id = utteranceId ?: return
                handler.post { finishUtterance(id) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val id = utteranceId ?: return
                handler.post { finishUtterance(id) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS error $errorCode для $utteranceId")
                val id = utteranceId ?: return
                handler.post { finishUtterance(id) }
            }
        })

        val waiting = pending.toList()
        pending.clear()
        waiting.forEach { item -> startUtterance(item.id, item.text, TextToSpeech.QUEUE_ADD) }
    }

    private fun startUtterance(id: String, text: String, queueMode: Int) {
        val params = android.os.Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        val result = tts.speak(text, queueMode, params, id)
        if (result != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TTS не принял фразу: $result")
            finishUtterance(id)
        }
    }

    private fun armWatchdog(id: String, text: String) {
        val timeoutMs = (text.length * 160L + 8_000L).coerceIn(10_000L, 30_000L)
        val runnable = Runnable {
            if (callbacks.containsKey(id)) {
                Log.w(TAG, "TTS watchdog: фраза $id не завершилась за $timeoutMs мс")
                finishUtterance(id)
            }
        }
        timeouts[id] = runnable
        handler.postDelayed(runnable, timeoutMs)
    }

    private fun finishUtterance(id: String) {
        timeouts.remove(id)?.let { handler.removeCallbacks(it) }
        val callback = callbacks.remove(id) ?: return
        callback.invoke()
    }

    override fun vibrateShort() {
        vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun vibrateDouble() {
        val timings = longArrayOf(0, 40, 90, 40)
        vibrator?.vibrate(VibrationEffect.createWaveform(timings, -1))
    }

    override fun shutdown() {
        isReady = false
        initFailed = true
        pending.clear()
        timeouts.values.forEach { handler.removeCallbacks(it) }
        timeouts.clear()
        callbacks.clear()
        tts.shutdown()
    }

    companion object {
        private const val TAG = "UgolkiTTS"

        fun create(context: Context): SpeechOutput {
            val appContext = context.applicationContext
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?
            }
            var output: SpeechOutput? = null
            val listener = object : TextToSpeech.OnInitListener {
                override fun onInit(status: Int) {
                    output?.onInit(status)
                }
            }
            val tts = TextToSpeech(appContext, listener)
            output = SpeechOutput(tts, audioManager, vibrator)
            return output!!
        }
    }
}
