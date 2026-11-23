package com.ugolki.assistant.ui

import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.TOTAL_SQUARES
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.voice.BlindInputState

data class GameUiState(
    val cells: List<Int> = List(TOTAL_SQUARES) { EMPTY },
    val seat: Seat = Seat.WHITE,
    val sideToMove: Int = WHITE,
    val plyCount: Int = 0,
    val status: Int = ONGOING,
    val lastMove: Move? = null,
    val selectedSq: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    /** Ход, который движок сделал за пользователя; его и надо повторить на доске. */
    val engineMove: Move? = null,
    val engineDepth: Int = 0,
    val isThinking: Boolean = false,
    val input: String = "",
    val message: String? = null,
    val canUndo: Boolean = false,
    /** Активен ли режим слепого ввода (две половины экрана для тапов). */
    val isBlindMode: Boolean = false,
    /** Состояние автомата слепого ввода. */
    val blindState: BlindInputState = BlindInputState(),
    /** Показывать только доску (без ввода и кнопок) после хода движка, ~3 сек. */
    val showBoardOnly: Boolean = false,
    /** Озвучивать ходы движка в наушники (только если гарнитура подключена). */
    val ttsEnabled: Boolean = true,
    /** Есть ли подключённая гарнитура. */
    val headsetConnected: Boolean = false,
    /** Непрерывный голосовой ввод включён: микрофон слушает сам, без кнопки. */
    val voiceEnabled: Boolean = true,
    /** Распознаватель сейчас слушает микрофон. */
    val isListening: Boolean = false,
    /** Правила расстановки (дома и цели) — для подсветки домов на доске. */
    val rules: GameRules = GameRules.STANDARD,
) {
    val isUserTurn: Boolean get() = sideToMove == seat.engineSide
    val isGameOver: Boolean get() = status != ONGOING
    val canEnterInput: Boolean get() = !isGameOver && !isThinking && !isUserTurn && !isBlindMode
}
