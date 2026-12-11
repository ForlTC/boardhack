package com.ugolki.assistant.games.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution

/** FEN начальной шахматной позиции. */
const val CHESS_START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** ID правил шахмат в сохранении: "standard" — начальная позиция. */
const val CHESS_STANDARD_RULES_ID = "standard"

/**
 * Порядок Square в chesslib: A1, B1, …, H8 — совпадает с канонической
 * нумерацией движка (0 = a1). Проверяется тестом.
 */
private val SQUARES: Array<Square> = Square.values()

/** Клетка движка (0 = a1) → Square chesslib. */
fun squareOf(sq: Int): Square = SQUARES[sq]

/** Square chesslib → клетка движка. */
fun Square.toEngineSq(): Int = ordinal

/** Фигура chesslib → [PieceView]; пусто → null. */
fun Piece.toPieceView(): PieceView? {
    if (this == Piece.NONE) return null
    val side = if (name.startsWith("WHITE_")) WHITE else BLACK
    val type = when (name.substringAfter('_')) {
        "PAWN" -> PieceType.PAWN
        "KNIGHT" -> PieceType.KNIGHT
        "BISHOP" -> PieceType.BISHOP
        "ROOK" -> PieceType.ROOK
        "QUEEN" -> PieceType.QUEEN
        "KING" -> PieceType.KING
        else -> return null
    }
    return PieceView(type, side)
}

/** Тип превращения UI → фигура chesslib стороны, которая ходит. */
fun PieceType.toChesslibPiece(side: Side): Piece = when (this) {
    PieceType.QUEEN -> if (side == Side.WHITE) Piece.WHITE_QUEEN else Piece.BLACK_QUEEN
    PieceType.ROOK -> if (side == Side.WHITE) Piece.WHITE_ROOK else Piece.BLACK_ROOK
    PieceType.BISHOP -> if (side == Side.WHITE) Piece.WHITE_BISHOP else Piece.BLACK_BISHOP
    PieceType.KNIGHT -> if (side == Side.WHITE) Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
    else -> Piece.NONE
}

/** Фигура превращения chesslib → тип UI. */
private fun Piece.toPromotionType(): PieceType? = when (this) {
    Piece.WHITE_QUEEN, Piece.BLACK_QUEEN -> PieceType.QUEEN
    Piece.WHITE_ROOK, Piece.BLACK_ROOK -> PieceType.ROOK
    Piece.WHITE_BISHOP, Piece.BLACK_BISHOP -> PieceType.BISHOP
    Piece.WHITE_KNIGHT, Piece.BLACK_KNIGHT -> PieceType.KNIGHT
    else -> null
}

/**
 * Сессия шахмат на chesslib: правила и легальность — chesslib (Apache-2.0),
 * поиск — внешний Stockfish. Реализация [GameSessionPort] с тем же
 * поведением, что у сессии уголков (apply/undo/rebuild-не-нужен).
 */
class ChessSession(
    seat: Seat,
    startFen: String = CHESS_START_FEN,
) : GameSessionPort {

    private val board = Board()
    private val startFen: String
    private val history = mutableListOf<UiMove>()
    private var last: UiMove? = null

    init {
        if (startFen != CHESS_START_FEN) {
            board.loadFromFen(startFen)
        }
        this.startFen = startFen
    }

    override val seat: Seat = seat
    override val sideToMove: Int
        get() = if (board.sideToMove == Side.WHITE) WHITE else BLACK
    override val plyCount: Int get() = history.size
    override val status: Int
        get() = when {
            board.isMated -> if (board.sideToMove == Side.WHITE) BLACK_WINS else WHITE_WINS
            board.isStaleMate -> DRAW
            board.isDraw -> DRAW
            else -> ONGOING
        }
    override val lastMove: UiMove? get() = last
    override val moves: List<UiMove> get() = history.toList()
    override val cells: List<PieceView?>
        get() = (0 until 64).map { board.getPiece(squareOf(it)).toPieceView() }
    override val boardSize: Int get() = 8
    override val isUserTurn: Boolean get() = sideToMove == seat.engineSide
    override val cornersRules: com.ugolki.assistant.engine.GameRules? get() = null

    override fun positionSnapshot(): GamePosition =
        GamePosition.Chess(
            startFen = startFen,
            movesUci = history.map { it.toUci() },
        )

    override fun legalMoves(): List<UiMove> {
        val legal = board.legalMoves()
        val seen = mutableSetOf<Pair<Int, Int>>()
        val result = mutableListOf<UiMove>()
        for (move in legal) {
            val key = move.from.toEngineSq() to move.to.toEngineSq()
            if (!seen.add(key)) continue // превращения схлопываем: из 1-4 вариантов в один ход
            val pieceType = board.getPiece(move.from).toPieceView()?.type
            result += move.toUiMove().copy(pieceType = pieceType)
        }
        return result
    }

    override fun apply(move: UiMove): SessionApplyResult {
        if (status != ONGOING) return SessionApplyResult.GameOver

        val piece = board.getPiece(squareOf(move.from))
        if (piece == Piece.NONE || piece.pieceSide() != board.sideToMove) {
            return SessionApplyResult.NotYourPiece
        }

        val matched = matchedLegalMove(move) ?: return SessionApplyResult.Illegal
        val movingType = piece.toPieceView()?.type
        if (!board.doMove(matched)) return SessionApplyResult.Illegal

        val applied = UiMove(
            from = matched.from.toEngineSq(),
            to = matched.to.toEngineSq(),
            path = listOf(matched.from.toEngineSq(), matched.to.toEngineSq()),
            promotion = matched.promotion.toPromotionType(),
            pieceType = movingType,
        )
        history += applied
        last = applied
        return SessionApplyResult.Applied(applied)
    }

    override fun resolveUserMove(fromUser: Int, toUser: Int): SessionApplyResult {
        if (fromUser !in 0 until 64 || toUser !in 0 until 64) return SessionApplyResult.Illegal
        return apply(UiMove(seat.toEngine(fromUser), seat.toEngine(toUser)))
    }

    override fun promotionOptions(fromUser: Int, toUser: Int): List<PieceType> {
        if (fromUser !in 0 until 64 || toUser !in 0 until 64) return emptyList()
        val from = squareOf(seat.toEngine(fromUser))
        val to = squareOf(seat.toEngine(toUser))
        val found = board.legalMoves()
            .filter { it.from == from && it.to == to && it.promotion != Piece.NONE }
            .mapNotNull { it.promotion.toPromotionType() }
            .toSet()
        if (found.isEmpty()) return emptyList()
        return listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
            .filter { it in found }
    }

    override fun resolveUserMove(
        fromUser: Int,
        toUser: Int,
        promotion: PieceType?,
    ): SessionApplyResult {
        if (fromUser !in 0 until 64 || toUser !in 0 until 64) return SessionApplyResult.Illegal
        val fromEngine = seat.toEngine(fromUser)
        val toEngine = seat.toEngine(toUser)
        return apply(
            UiMove(
                from = fromEngine,
                to = toEngine,
                path = listOf(fromEngine, toEngine),
                promotion = promotion,
            ),
        )
    }

    override fun undo(): Boolean {
        val undone = board.undoMove() ?: return false
        if (history.isNotEmpty()) history.removeAt(history.lastIndex)
        last = history.lastOrNull()
        return true
    }

    override fun resolveVoiceInput(recognized: List<String>): VoiceMoveResolution =
        ChessVoiceResolver.resolve(this, recognized)

    override fun saveState(): SavedGameState {
        val fen = startFen
        return SavedGameState(
            seatBlack = seat.engineSide == BLACK,
            boardFlipped = seat.flipped,
            rulesId = CHESS_STANDARD_RULES_ID,
            startCells = null,
            moves = history.map { it.from to it.to },
            movesDetailed = history.map { it.toUci() }.joinToString(";"),
            startFen = fen,
        )
    }

    /** Ищет легальный ход по клеткам и (если задано) фигуре превращения. */
    private fun matchedLegalMove(move: UiMove): Move? {
        val from = squareOf(move.from)
        val to = squareOf(move.to)
        val legal = board.legalMoves().filter { it.from == from && it.to == to }
        if (legal.isEmpty()) return null
        move.promotion?.let { wanted ->
            legal.firstOrNull { it.promotion == wanted.toChesslibPiece(board.sideToMove) }
                ?.let { return it }
        }
        // Без указания превращения берём ферзя — самый частый выбор.
        return legal.firstOrNull { it.promotion == Piece.NONE }
            ?: legal.firstOrNull {
                it.promotion == Piece.WHITE_QUEEN || it.promotion == Piece.BLACK_QUEEN
            }
            ?: legal.first()
    }

    private fun Piece.pieceSide(): Side = if (name.startsWith("WHITE_")) Side.WHITE else Side.BLACK

    companion object {
        /**
         * Восстановление из сохранения; null — если FEN битый или ход
         * нелегален. Партия без ходов валидна (позиция из редактора).
         * Старые сохранения хранили FEN в [SavedGameState.rulesId].
         */
        fun restore(saved: com.ugolki.assistant.games.core.SavedGameState): ChessSession? {
            val fen = saved.startFen?.takeIf { it.isNotBlank() }
                ?: when (saved.rulesId) {
                    CHESS_STANDARD_RULES_ID, "" -> CHESS_START_FEN
                    else -> saved.rulesId
                }
            val session = try {
                ChessSession(seat = saved.seat, startFen = fen)
            } catch (_: Exception) {
                return null
            }
            if (!session.replay(saved.movesDetailed, saved.moves)) return null
            return session
        }
    }

    /** Перепроигрывает историю; false — если какой-то ход нелегален. */
    private fun replay(movesDetailed: String?, pairs: List<Pair<Int, Int>>): Boolean {
        if (!movesDetailed.isNullOrBlank()) {
            for (uci in movesDetailed.split(";")) {
                if (uci.isBlank()) continue
                val move = uiMoveFromUci(uci.trim()) ?: return false
                if (apply(move) !is SessionApplyResult.Applied) return false
            }
            return true
        }
        for ((from, to) in pairs) {
            if (apply(UiMove(from, to)) !is SessionApplyResult.Applied) return false
        }
        return true
    }
}

/** Ход chesslib → [UiMove] (без типа фигуры — он ставится при применении). */
fun Move.toUiMove(): UiMove = UiMove(
    from = from.toEngineSq(),
    to = to.toEngineSq(),
    path = listOf(from.toEngineSq(), to.toEngineSq()),
    promotion = promotion.toPromotionType(),
)

/** [UiMove] → UCI-строка ("e2e4", "e7e8q"). */
fun UiMove.toUci(): String = buildString {
    append(fileChar(from)).append(rankChar(from))
    append(fileChar(to)).append(rankChar(to))
    promotion?.let { append(it.toUciChar()) }
}

/** UCI-строка → [UiMove]; null — если формат неверный. */
fun uiMoveFromUci(uci: String): UiMove? {
    val clean = uci.trim().lowercase()
    if (clean.length !in 4..5) return null
    val from = engineSqFrom(clean.substring(0, 2)) ?: return null
    val to = engineSqFrom(clean.substring(2, 4)) ?: return null
    val promotion = if (clean.length == 5) promotionFromUci(clean[4]) else null
    return UiMove(from = from, to = to, path = listOf(from, to), promotion = promotion)
}

private fun engineSqFrom(text: String): Int? {
    if (text.length != 2) return null
    val file = text[0] - 'a'
    val rank = text[1] - '1'
    if (file !in 0..7 || rank !in 0..7) return null
    return rank * 8 + file
}

private fun fileChar(sq: Int): Char = 'a' + (sq % 8)
private fun rankChar(sq: Int): Char = '1' + (sq / 8)

private fun PieceType.toUciChar(): String = when (this) {
    PieceType.QUEEN -> "q"
    PieceType.ROOK -> "r"
    PieceType.BISHOP -> "b"
    PieceType.KNIGHT -> "n"
    else -> ""
}

private fun promotionFromUci(c: Char): PieceType? = when (c) {
    'q' -> PieceType.QUEEN
    'r' -> PieceType.ROOK
    'b' -> PieceType.BISHOP
    'n' -> PieceType.KNIGHT
    else -> null
}
