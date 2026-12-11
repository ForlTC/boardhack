package com.ugolki.assistant.games.core

import com.ugolki.assistant.game.Seat

/** Результат применения хода к сессии. */
sealed interface SessionApplyResult {
    data class Applied(val move: UiMove) : SessionApplyResult
    data object NotYourPiece : SessionApplyResult
    data object Illegal : SessionApplyResult
    data object GameOver : SessionApplyResult
}

/** Результат сопоставления распознанных фраз с легальными ходами. */
sealed interface VoiceMoveResolution {
    /** Ровно один легальный ход подходит — можно применять. */
    data class Applied(val move: UiMove) : VoiceMoveResolution
    /** Подходят несколько — нужно уточнение. */
    data class Ambiguous(val moves: List<UiMove>) : VoiceMoveResolution
    /** Ни один вариант не сходится. */
    data object NotUnderstood : VoiceMoveResolution
}

/**
 * Состояние физической партии — общий интерфейс для всех игр. Реализация
 * уголков оборачивает существующий [com.ugolki.assistant.game.GameSession],
 * шахматы и шашки появятся на своих этапах.
 *
 * Канонические координаты движка внутри, пользовательские — на границе
 * через [Seat].
 */
interface GameSessionPort {

    val seat: Seat
    val sideToMove: Int
    val plyCount: Int
    val status: Int
    val lastMove: UiMove?
    /** Полная история ходов — для отмены и команды «ещё раз». */
    val moves: List<UiMove>
    /** Клетки канонической позиции; пустая клетка — null. */
    val cells: List<PieceView?>
    val boardSize: Int
    val isUserTurn: Boolean

    /**
     * Правила расстановки (дома и цели). Только у уголков; другие игры
     * возвращают null. Наследие уголков — уйдёт при обобщении диалогов.
     */
    val cornersRules: com.ugolki.assistant.engine.GameRules?

    /** Позиция для передачи в [EnginePort]. */
    fun positionSnapshot(): GamePosition

    fun legalMoves(): List<UiMove>

    fun apply(move: UiMove): SessionApplyResult

    /** Ход задан клетками в системе координат пользователя. */
    fun resolveUserMove(fromUser: Int, toUser: Int): SessionApplyResult

    /**
     * Фигуры превращения, доступные для хода клетками пользователя;
     * пустой список — обычный ход. Нужно слепому вводу в шахматах.
     */
    fun promotionOptions(fromUser: Int, toUser: Int): List<PieceType> = emptyList()

    /** Ход клетками пользователя с явной фигурой превращения (шахматы). */
    fun resolveUserMove(
        fromUser: Int,
        toUser: Int,
        promotion: PieceType?,
    ): SessionApplyResult = resolveUserMove(fromUser, toUser)

    /**
     * Маршрут из 2+ пользовательских клеток. Уголки и шахматы используют
     * только первые две клетки; шашки применяют всю цепочку взятий.
     */
    fun resolveRoute(route: List<Int>): SessionApplyResult =
        resolveUserMove(route.first(), route.last())

    /** Отменяет последний полуход; false, если истории нет. */
    fun undo(): Boolean

    /**
     * Сопоставляет распознанные фразы с легальными ходами (без изменения
     * позиции). Реализация каждой игры — свой парсер разговорной речи.
     */
    fun resolveVoiceInput(recognized: List<String>): VoiceMoveResolution

    /** Сериализация для DataStore: сторона, старт, история ходов. */
    fun saveState(): SavedGameState
}

/**
 * Сохраняемое состояние партии в машинно-независимом виде. Конкретный
 * формат полей задаёт реализация плагина (уголки: rulesId + startCells +
 * «from,to;from,to», шахматы позже: FEN + ходы и т.д.).
 */
data class SavedGameState(
    val seatBlack: Boolean,
    val boardFlipped: Boolean,
    val rulesId: String,
    val startCells: List<Int>?,
    /** Пары (from, to) канонических клеток в порядке применения. */
    val moves: List<Pair<Int, Int>>,
    /**
     * Полная запись ходов в формате игры (шахматы: UCI "e2e4;e7e8q" —
     * сохраняет превращения). Если задана, восстановление использует её,
     * иначе пары [moves].
     */
    val movesDetailed: String? = null,
    val startFen: String? = null,
    /**
     * Партия начата из редактора позиции. Флаг хранится вместе с партией,
     * поэтому пункт «как сейчас (из редактора)» в диалоге новой игры
     * зависит только от происхождения текущей партии и переживает
     * перезапуск приложения и переключение игр.
     */
    val fromEditor: Boolean = false,
) {
    val seat: Seat
        get() = Seat.of(if (seatBlack) Seat.BLACK else Seat.WHITE, boardFlipped)
}
