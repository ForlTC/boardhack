package com.ugolki.assistant.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.voice.SpeechPhrases
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Smoke-тесты порядка настроек. Проверяют только структуру экрана:
 * буквы и цифры идут сразу после команд отмены и повтора, а «Реплики» —
 * ниже; отдельного заголовка «Команды для голоса» больше нет.
 */
class SettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setSettingsContent() {
        composeRule.setContent {
            MaterialTheme {
                SettingsScreen(
                    inputMode = InputMode.VOICE,
                    onInputModeChanged = {},
                    speakWithoutHeadset = false,
                    onSpeakWithoutHeadsetChanged = {},
                    ttsSpeechRate = 1.0f,
                    onTtsSpeechRateChanged = {},
                    ttsVolume = 0.7f,
                    onTtsVolumeChanged = {},
                    voiceCancelCommand = "нет стоп",
                    onVoiceCancelCommandChanged = {},
                    voiceRepeatCommand = "ещё раз",
                    onVoiceRepeatCommandChanged = {},
                    phrases = SpeechPhrases(),
                    onPhrasesChanged = {},
                    timeBudgetSeconds = 1.5f,
                    onTimeBudgetChanged = {},
                    currentGame = GameId.CHESS,
                    level = 3,
                    onLevelChanged = {},
                    language = com.ugolki.assistant.i18n.AppLanguage.RU,
                    onLanguageChanged = {},
                    onOpenHelp = {},
                    onResetSettings = {},
                    onBack = {},
                )
            }
        }
    }

    private fun topOf(text: String): Float =
        composeRule
            .onNodeWithText(text, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
            .top
            .value

    @Test
    fun voiceCommandsTitleIsGone() {
        setSettingsContent()
        composeRule
            .onAllNodesWithText("Команды для голоса", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun lettersAndDigitsFollowCancelAndRepeat() {
        setSettingsContent()
        val cancel = topOf("Команда отмены")
        val repeat = topOf("Команда повтора")
        val letters = topOf("Буквы (a–h)")
        val digits = topOf("Цифры (1–8)")

        assertTrue("отмена должна быть выше букв: $cancel >= $letters", cancel < letters)
        assertTrue("повтор должен быть выше букв: $repeat >= $letters", repeat < letters)
        assertTrue("отмена должна быть выше цифр: $cancel >= $digits", cancel < digits)
        assertTrue("повтор должен быть выше цифр: $repeat >= $digits", repeat < digits)
    }

    @Test
    fun lettersAndDigitsAreAbovePhrases() {
        setSettingsContent()
        val letters = topOf("Буквы (a–h)")
        val digits = topOf("Цифры (1–8)")
        val phrases = topOf("Реплики")

        assertTrue("буквы должны быть выше реплик: $letters >= $phrases", letters < phrases)
        assertTrue("цифры должны быть выше реплик: $digits >= $phrases", digits < phrases)
    }
}
