package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.GameStatus
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.manOf

sealed interface ApplyResult {
    data class Applied(val move: Move) : ApplyResult
    data object NotYourPiece : ApplyResult
    data object Illegal : ApplyResult
    data object GameOver : ApplyResult
}

/** Иммутабельный снимок партии для UI. Клетки — в каноническом порядке движка. */
data class GameSnapshot(
    val cells: List<Int>,
    val sideToMove: Int,
    val plyCount: Int,
    val seat: Seat,
    val status: Int,
    val lastMove: Move?,
    val legalMoves: List<Move>,
)

/**
 * Состояние физической партии.
 *
 * Сессия не знает о поиске и UI: она только хранит позицию, проверяет ходы
 * по правилам и умеет отменять полуходы. Канонические координаты движка
 * внутри, пользовательские — на границе через [Seat].
 */
class GameSession(
    val rules: GameRules = GameRules.STANDARD,
    val seat: Seat,
    initialBoard: Board = rules.initialBoard(),
    initialPlyCount: Int = 0,
) {
    private val startBoard = Board(initialBoard)
    private val initialPly = initialPlyCount
    private var board = Board(initialBoard)
    private val appliedMoves = mutableListOf<Move>()

    var plyCount: Int = initialPlyCount
        private set

    val sideToMove: Int get() = if (plyCount % 2 == 0) WHITE else BLACK

    val moves: List<Move> get() = appliedMoves.toList()

    val lastMove: Move? get() = appliedMoves.lastOrNull()

    val isUserTurn: Boolean get() = sideToMove == seat.engineSide

    fun boardCopy(): Board = Board(board)

    /** Клетки стартовой позиции (0..63) — сохраняются вместе с партией. */
    fun startBoardCells(): IntArray = startBoard.snapshot()

    fun legalMoves(): List<Move> = MoveGenerator.generateLegalMoves(board, sideToMove)

    fun status(): Int = statusWith(legalMoves())

    fun apply(move: Move): ApplyResult {
        val legal = legalMoves()
        if (statusWith(legal) != ONGOING) return ApplyResult.GameOver

        val man = board.get(move.from)
        if (man != manOf(sideToMove)) return ApplyResult.NotYourPiece

        val matched = legal.firstOrNull { it.from == move.from && it.to == move.to }
            ?: return ApplyResult.Illegal

        board.set(matched.from, EMPTY)
        board.set(matched.to, man)
        appliedMoves += matched
        plyCount++
        return ApplyResult.Applied(matched)
    }

    /** Применяет ход, заданный клетками в системе координат пользователя. */
    fun resolveUserMove(fromUser: Int, toUser: Int): ApplyResult {
        if (fromUser !in 0 until 64 || toUser !in 0 until 64) return ApplyResult.Illegal
        return apply(Move(seat.toEngine(fromUser), seat.toEngine(toUser)))
    }

    fun undo(): Boolean {
        if (appliedMoves.isEmpty()) return false
        appliedMoves.removeAt(appliedMoves.lastIndex)
        rebuild()
        return true
    }

    fun snapshot(): GameSnapshot {
        val legal = legalMoves()
        return GameSnapshot(
            cells = board.snapshot().toList(),
            sideToMove = sideToMove,
            plyCount = plyCount,
            seat = seat,
            status = statusWith(legal),
            lastMove = lastMove,
            legalMoves = legal,
        )
    }

    private fun statusWith(legal: List<Move>): Int {
        val rulesStatus = GameStatus.checkStatus(board, sideToMove, plyCount, rules)
        if (rulesStatus != ONGOING) return rulesStatus
        // GameStatus не генерирует ходы (это горячий путь поиска), поэтому
        // «нет ходов» проверяем здесь.
        if (legal.isEmpty()) {
            return if (sideToMove == WHITE) BLACK_WINS else WHITE_WINS
        }
        return ONGOING
    }

    private fun rebuild() {
        board = Board(startBoard)
        for (move in appliedMoves) {
            val man = board.get(move.from)
            board.set(move.from, EMPTY)
            board.set(move.to, man)
        }
        plyCount = initialPly + appliedMoves.size
    }
}
