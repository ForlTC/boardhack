package com.ugolki.assistant.games.corners

import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.MoveCandidate.Ambiguous
import com.ugolki.assistant.game.MoveCandidate.Applied
import com.ugolki.assistant.game.MoveCandidate.NotUnderstood
import com.ugolki.assistant.game.MoveCandidates
import com.ugolki.assistant.game.MoveEngine
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.EngineSearchResult
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution

/** Фигура уголков (EMPTY/WHITE_MAN/BLACK_MAN) → [PieceView]; пусто → null. */
fun cornerPieceToView(piece: Int): PieceView? = when (piece) {
    WHITE_MAN -> PieceView(PieceType.MAN, com.ugolki.assistant.engine.WHITE)
    BLACK_MAN -> PieceView(PieceType.MAN, com.ugolki.assistant.engine.BLACK)
    else -> null
}

fun Move.toUiMove(): UiMove = UiMove(from = from, to = to, path = path, pieceType = PieceType.MAN)

/**
 * Обёртка [GameSession] под общий порт. Логика партии целиком остаётся
 * в GameSession — адаптер только переводит типы движка в типы UI.
 */
class CornersGameSessionAdapter(
    val session: GameSession,
) : GameSessionPort {

    override val seat: Seat get() = session.seat
    override val sideToMove: Int get() = session.sideToMove
    override val plyCount: Int get() = session.plyCount
    override val status: Int get() = session.status()
    override val lastMove: UiMove? get() = session.lastMove?.toUiMove()
    override val moves: List<UiMove> get() = session.moves.map { it.toUiMove() }
    override val cells: List<PieceView?>
        get() = session.snapshot().cells.map { cornerPieceToView(it) }
    override val boardSize: Int get() = 8
    override val isUserTurn: Boolean get() = session.isUserTurn
    override val cornersRules: com.ugolki.assistant.engine.GameRules get() = session.rules

    override fun positionSnapshot(): GamePosition =
        GamePosition.Corners(board = session.boardCopy(), rules = session.rules)

    override fun legalMoves(): List<UiMove> = session.legalMoves().map { it.toUiMove() }

    override fun apply(move: UiMove): SessionApplyResult =
        when (val result = session.apply(Move(move.from, move.to))) {
            is com.ugolki.assistant.game.ApplyResult.Applied ->
                SessionApplyResult.Applied(result.move.toUiMove())
            com.ugolki.assistant.game.ApplyResult.NotYourPiece -> SessionApplyResult.NotYourPiece
            com.ugolki.assistant.game.ApplyResult.Illegal -> SessionApplyResult.Illegal
            com.ugolki.assistant.game.ApplyResult.GameOver -> SessionApplyResult.GameOver
        }

    override fun resolveUserMove(fromUser: Int, toUser: Int): SessionApplyResult =
        when (val result = session.resolveUserMove(fromUser, toUser)) {
            is com.ugolki.assistant.game.ApplyResult.Applied ->
                SessionApplyResult.Applied(result.move.toUiMove())
            com.ugolki.assistant.game.ApplyResult.NotYourPiece -> SessionApplyResult.NotYourPiece
            com.ugolki.assistant.game.ApplyResult.Illegal -> SessionApplyResult.Illegal
            com.ugolki.assistant.game.ApplyResult.GameOver -> SessionApplyResult.GameOver
        }

    override fun undo(): Boolean = session.undo()

    override fun resolveVoiceInput(recognized: List<String>): VoiceMoveResolution =
        when (val candidate = MoveCandidates.candidatesFor(session, recognized)) {
            is Applied -> VoiceMoveResolution.Applied(candidate.move.toUiMove())
            is Ambiguous -> VoiceMoveResolution.Ambiguous(candidate.moves.map { it.toUiMove() })
            is NotUnderstood -> VoiceMoveResolution.NotUnderstood
        }

    override fun saveState(): SavedGameState = SavedGameState(
        seatBlack = session.seat.engineSide == com.ugolki.assistant.engine.BLACK,
        boardFlipped = session.seat.flipped,
        rulesId = session.rules.id,
        startCells = session.startBoardCells().toList(),
        moves = session.moves.map { it.from to it.to },
    )
}

/** Обёртка [MoveEngine] под общий порт. */
class CornersEngineAdapter(
    private val moveEngine: MoveEngine,
) : EnginePort {

    override suspend fun search(
        position: GamePosition,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
    ): EngineSearchResult {
        val corners = position as GamePosition.Corners
        val result = moveEngine.search(
            board = corners.board,
            sideToMove = sideToMove,
            plyCount = plyCount,
            timeBudgetMs = timeBudgetMs,
            rules = corners.rules,
        )
        return EngineSearchResult(move = result.move?.toUiMove(), depth = result.depth)
    }
}

/** Клетки стартовой позиции → [Board] для конфига из редактора. */
fun boardFromCells(cells: List<Int>): Board = Board.empty().apply {
    for (sq in cells.indices) set(sq, cells[sq])
}
