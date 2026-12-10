package com.ugolki.assistant.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.ugolki.assistant.engine.TOTAL_SQUARES
import com.ugolki.assistant.games.core.GameId
import org.junit.Rule
import org.junit.Test

/**
 * Базовый smoke-тест игрового экрана: экран рисуется, в шапке видно
 * название игры, доска на месте, основные кнопки существуют.
 */
class GameScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun gameScreenRendersBasics() {
        composeRule.setContent {
            MaterialTheme {
                GameScreen(
                    state = GameUiState(
                        cells = List(TOTAL_SQUARES) { null },
                        currentGame = GameId.CORNERS,
                    ),
                    onSquareTap = { _ -> },
                    onUndo = {},
                    onNewGame = { _, _ -> },
                    onNewGameForCurrent = { _, _, _ -> },
                    onSetLevel = { _ -> },
                    onSwitchGame = { _ -> },
                    onBlindSelect = { _ -> },
                    onBlindConfirm = {},
                    onBlindCancel = {},
                    onRepeatEngineMove = {},
                    onToggleBlindMode = {},
                    onToggleVoice = {},
                    onToggleTts = {},
                    onOpenSettings = {},
                    onOpenEditor = {},
                )
            }
        }

        composeRule.onNodeWithText("Уголки").assertIsDisplayed()
        composeRule.onNodeWithTag("game_board").assertExists()
        composeRule.onNodeWithText("Отменить").assertExists()
        composeRule.onNodeWithText("Новая игра").assertExists()
        composeRule.onNodeWithText("Настройки").assertExists()
        composeRule.onNodeWithText("Редактор позиции").assertExists()
    }
}
