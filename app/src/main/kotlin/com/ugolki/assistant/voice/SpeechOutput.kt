package com.ugolki.assistant.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Обёртка над TextToSpeech: русская локаль, озвучивание в гарнитуру или
 * (если разрешено настройкой) в динамик телефона. Кто и когда говорит,
 * решает ViewModel; вибрация здесь не используется.
 *
 * Громкость ползунка применяется к каждой фразе отдельно
 * (KEY_PARAM_VOLUME) и не трогает системную громкость.
 */
class SpeechOutput private constructor(
    private val tts: TextToSpeech,
    private val audioManager: AudioManager,
    private val vibrator: Vibrator?,
) : SpeechSynthesizer, TextToSpeech.OnInitListener {

    override var isEnabled: Boolean = true

    /** Разрешено ли говорить в динамик телефона без наушников (настройка). */
    @Volatile
    override var speakWithoutHeadset: Boolean = false

    override var speechRate: Float = 1.0f
        set(value) {
            field = value
            tts.setSpeechRate(value.coerceIn(0.5f, 2.0f))
        }

    /** Громкость фразы 0..1 относительно системной громкости мультимедиа. */
    @Volatile
    override var volume: Float = 0.7f

    @Volatile private var isReady = false

    /**
     * Только настоящие гарнитуры. Именованные константы обязательны:
     * числовые значения из другой таблицы (AudioSystem) совпали с
     * TYPE_BUILTIN_SPEAKER и «наушниками» считался динамик телефона.
     */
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
        if (!isEnabled || !isReady || !speakerAllowed) {
            // Молчим: нет гарнитуры и нет разрешения на динамик, выключено
            // или голос не готов. Вибрация здесь не нужна: она осталась
            // только в слепом вводе, где ViewModel даёт её явно.
            onDone?.invoke()
            return
        }
        doneCallback = onDone
        val params = android.os.Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
    }

    override fun onInit(status: Int) {
        isReady = status == TextToSpeech.SUCCESS
        if (isReady) {
            val result = tts.setLanguage(Locale("ru", "RU"))
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                isReady = false
            } else {
                // Скорость, заданную до готовности TTS, нужно применить заново.
                tts.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            }
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId == UTTERANCE_ID) {
                    doneCallback?.invoke()
                    doneCallback = null
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == UTTERANCE_ID) {
                    doneCallback?.invoke()
                    doneCallback = null
                }
            }
        })
    }

    /** Колбэк текущей фразы: снимается, когда фраза договорена или сорвалась. */
    @Volatile
    private var doneCallback: (() -> Unit)? = null

    override fun vibrateShort() {
        vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun vibrateDouble() {
        val timings = longArrayOf(0, 40, 90, 40)
        vibrator?.vibrate(VibrationEffect.createWaveform(timings, -1))
    }

    override fun shutdown() {
        tts.shutdown()
    }

    companion object {
        private const val UTTERANCE_ID = "UgolkiTTS"

        fun create(context: Context): SpeechOutput {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?
            }
            var output: SpeechOutput? = null
            val listener = object : TextToSpeech.OnInitListener {
                override fun onInit(status: Int) {
                    output?.onInit(status)
                }
            }
            val tts = TextToSpeech(context, listener)
            output = SpeechOutput(tts, audioManager, vibrator)
            return output!!
        }
    }
}
