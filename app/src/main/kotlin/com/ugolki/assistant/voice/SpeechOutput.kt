package com.ugolki.assistant.voice

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Обёртка над TextToSpeech: русская локаль, озвучивание только в гарнитуру.
 * Без гарнитуры — молчит и вибрирует коротко.
 */
class SpeechOutput private constructor(
    private val tts: TextToSpeech,
    private val audioManager: AudioManager,
    private val vibrator: Vibrator?,
) : SpeechSynthesizer, TextToSpeech.OnInitListener {

    override var isEnabled: Boolean = true
    @Volatile private var isReady = false

    override val isHeadsetConnected: Boolean
        get() = audioManager.getDevices(AudioManager.GET_DEVICES_ALL).any { device ->
            when (device.type) {
                10, // TYPE_WIRED_HEADSET
                2,  // TYPE_BLUETOOTH_SCO
                5,  // TYPE_BLUETOOTH_A2DP
                7,  // TYPE_BLUETOOTH_HEARING_AID
                8,  // TYPE_BLUETOOTH_HEADSET
                26, // TYPE_WIRED_HEADPHONES
                -> true
                else -> false
            }
        }

    override fun speak(text: String, onDone: (() -> Unit)?) {
        if (!isEnabled || !isReady || !isHeadsetConnected) {
            // Молчим: нет гарнитуры, выключено или голос не готов.
            vibrateShort()
            onDone?.invoke()
            return
        }
        doneCallback = onDone
        val params = android.os.Bundle()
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

    override fun vibrateLong() {
        vibrator?.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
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
