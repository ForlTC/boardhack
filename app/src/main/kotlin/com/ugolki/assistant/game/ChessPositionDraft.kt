package com.ugolki.assistant.game

import com.github.bhlangonijr.chesslib.Board
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView

/**
 * Черновик шахматной позиции для редактора.
 *
 * Клетки хранятся в канонических координатах движка (0 = a1), а доска
 * рисуется из рамки пользователя: при игре чёрными нижний ряд — это
 * восьмая горизонталь. Сторона пользователя и сторона первого хода
 * выбираются независимо: «вы играете белыми» не означает «белые ходят
 * первыми» в произвольной позиции.
 */
data class ChessPositionDraft(
    val cells: List<PieceView?> = List(64) { null },
    val placing: PieceView = PieceView(PieceType.PAWN, WHITE),
    val userSide: Int = WHITE,
    val sideToMove: Int = WHITE,
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true,
    val mirrorEnabled: Boolean = false,
) {

    /**
     * Сериализация черновика в строку для DataStore: клетки, сторона
     * пользователя, зеркало, первый ход, права рокировки и выбранная фигура.
     * Старые строки (без новых полей) читаются с прежними значениями.
     */
    fun serialize(): String {
        val cellTokens = cells.map { piece ->
            if (piece == null) "." else piece.toFenChar().toString()
        }
        val castling = buildString {
            append(if (whiteKingSide) '1' else '0')
            append(if (whiteQueenSide) '1' else '0')
            append(if (blackKingSide) '1' else '0')
            append(if (blackQueenSide) '1' else '0')
        }
        return cellTokens.joinToString(",") +
            "|$userSide|${if (mirrorEnabled) 1 else 0}" +
            "|$sideToMove|$castling|${placing.toDraftCode()}"
    }

    companion object {
        /** Восстанавливает черновик из строки, полученной в [serialize]. */
        fun deserialize(data: String): ChessPositionDraft {
            val parts = data.split("|")
            val cellPart = parts.firstOrNull() ?: ""
            val userSide = parts.getOrNull(1)?.toIntOrNull() ?: WHITE
            val mirrorEnabled = parts.getOrNull(2)?.toIntOrNull() == 1
            val sideToMove = parts.getOrNull(3)?.toIntOrNull() ?: WHITE
            val castling = parts.getOrNull(4).orEmpty()
            val placing = draftCodeToPiece(parts.getOrNull(5))
            val cellTokens = cellPart.split(",").map { it.trim() }
            val cells = cellTokens.mapIndexed { index, token ->
                when {
                    token.isEmpty() || token == "." -> null
                    else -> {
                        val ch = token.first()
                        val side = if (ch.isUpperCase()) WHITE else BLACK
                        val type = when (ch.uppercaseChar()) {
                            'P' -> PieceType.PAWN
                            'N' -> PieceType.KNIGHT
                            'B' -> PieceType.BISHOP
                            'R' -> PieceType.ROOK
                            'Q' -> PieceType.QUEEN
                            'K' -> PieceType.KING
                            else -> PieceType.PAWN
                        }
                        PieceView(type, side)
                    }
                }
            }.take(64)
            val paddedCells = cells + List(64 - cells.size) { null }
            return ChessPositionDraft(
                cells = paddedCells,
                placing = placing ?: PieceView(PieceType.PAWN, WHITE),
                userSide = userSide,
                sideToMove = sideToMove,
                whiteKingSide = castling.getOrNull(0) != '0',
                whiteQueenSide = castling.getOrNull(1) != '0',
                blackKingSide = castling.getOrNull(2) != '0',
                blackQueenSide = castling.getOrNull(3) != '0',
                mirrorEnabled = mirrorEnabled,
            )
        }
    }

    /** Рамка пользователя: белые снизу или чёрные снизу. */
    val seat: Seat
        get() = Seat.of(if (userSide == BLACK) Seat.BLACK else Seat.WHITE, flipped = false)

    /** Ставит/убирает фигуру; при зеркале добавляет противоположную фигуру на зеркальную клетку (ровно над/под). */
    fun place(userSq: Int, seat: Seat = this.seat): ChessPositionDraft {
        if (userSq !in 0 until 64) return this
        val engineSq = seat.toEngine(userSq)
        val next = if (cells[engineSq] == placing) null else placing
        val newCells = cells.toMutableList().also { it[engineSq] = next }

        if (mirrorEnabled) {
            val mirror = verticalMirror(engineSq)
            newCells[mirror] = if (next != null) PieceView(next.type, opposite(next.side)) else null
        }
        return copy(cells = newCells)
    }

    fun clearPieces(): ChessPositionDraft = copy(cells = List(64) { null })

    fun setPlacing(piece: PieceView): ChessPositionDraft = copy(placing = piece)

    fun setUserSide(side: Int): ChessPositionDraft = copy(userSide = side)

    fun setSideToMove(side: Int): ChessPositionDraft = copy(sideToMove = side)

    /** Включает/выключает зеркальную расстановку; при включении отзеркаливает текущую позицию. */
    fun setMirrorEnabled(enabled: Boolean): ChessPositionDraft {
        if (enabled == mirrorEnabled) return this
        if (!enabled) return copy(mirrorEnabled = false)

        val newCells = cells.toMutableList()
        for (sq in 0 until 64) {
            val piece = newCells[sq]
            if (piece != null) {
                val mirror = verticalMirror(sq)
                newCells[mirror] = PieceView(piece.type, opposite(piece.side))
            }
        }
        return copy(cells = newCells, mirrorEnabled = true)
    }

    /** Вертикальное отражение: тот же столбец, противоположный ряд (ровно над/под). */
    private fun verticalMirror(sq: Int): Int = (7 - sq / 8) * 8 + (sq % 8)

    private fun opposite(side: Int): Int = if (side == WHITE) BLACK else WHITE

    /** FEN с правами рокировки из чекбоксов; en passant всегда «-». */
    fun toFen(): String {
        val board = buildString {
            for (rank in 7 downTo 0) {
                var empty = 0
                for (file in 0..7) {
                    val piece = cells[rank * 8 + file]
                    if (piece == null) {
                        empty++
                        continue
                    }
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(piece.toFenChar())
                }
                if (empty > 0) append(empty)
                if (rank > 0) append('/')
            }
        }
        // Право рокировки попадает в FEN только если король и ладья
        // действительно стоят на своих местах: иначе chesslib получит
        // позицию с невозможными правами.
        val castling = buildString {
            if (whiteKingSide && hasCastling(WHITE, kingSq = 4, rookSq = 7)) append('K')
            if (whiteQueenSide && hasCastling(WHITE, kingSq = 4, rookSq = 0)) append('Q')
            if (blackKingSide && hasCastling(BLACK, kingSq = 60, rookSq = 63)) append('k')
            if (blackQueenSide && hasCastling(BLACK, kingSq = 60, rookSq = 56)) append('q')
        }.ifEmpty { "-" }
        return "$board ${if (sideToMove == WHITE) "w" else "b"} $castling - 0 1"
    }

    private fun hasCastling(side: Int, kingSq: Int, rookSq: Int): Boolean =
        cells[kingSq] == PieceView(PieceType.KING, side) &&
            cells[rookSq] == PieceView(PieceType.ROOK, side)

    /** null — позицию можно начинать; иначе текст ошибки для UI. */
    fun validationError(
        language: com.ugolki.assistant.i18n.AppLanguage =
            com.ugolki.assistant.i18n.AppLanguage.RU,
    ): String? {
        val en = language == com.ugolki.assistant.i18n.AppLanguage.EN
        val whiteKings = cells.count { it?.type == PieceType.KING && it.side == WHITE }
        val blackKings = cells.count { it?.type == PieceType.KING && it.side == BLACK }
        if (whiteKings != 1) {
            return if (en) "Exactly one white king is required" else "На доске должен быть ровно один белый король"
        }
        if (blackKings != 1) {
            return if (en) "Exactly one black king is required" else "На доске должен быть ровно один чёрный король"
        }

        for (rank in listOf(0, 7)) {
            for (file in 0..7) {
                if (cells[rank * 8 + file]?.type == PieceType.PAWN) {
                    return if (en) {
                        "Pawns cannot stand on the first or last rank"
                    } else {
                        "Пешки не могут стоять на первой или последней линии"
                    }
                }
            }
        }

        val fen = toFen()
        try {
            Board().loadFromFen(fen)
        } catch (_: Exception) {
            return if (en) "The position fails FEN validation" else "Позиция не проходит проверку FEN"
        }
        // chesslib уже проверил структуру; осталось убедиться, что сторона,
        // которая не ходит, не оставлена под шахом.
        val other = if (sideToMove == WHITE) BLACK else WHITE
        val fields = fen.split(" ").toMutableList()
        fields[1] = if (other == WHITE) "w" else "b"
        val otherBoard = try {
            Board().also { it.loadFromFen(fields.joinToString(" ")) }
        } catch (_: Exception) {
            return if (en) "The position fails FEN validation" else "Позиция не проходит проверку FEN"
        }
        if (otherBoard.isKingAttacked) {
            return if (en) {
                "The side not to move cannot be in check"
            } else {
                "Сторона, которая не ходит, не может быть под шахом"
            }
        }
        return null
    }
}

/** [PieceView] → буква FEN; шашки в шахматный FEN не попадают. */
fun PieceView.toFenChar(): Char = when (type) {
    PieceType.PAWN -> if (side == WHITE) 'P' else 'p'
    PieceType.KNIGHT -> if (side == WHITE) 'N' else 'n'
    PieceType.BISHOP -> if (side == WHITE) 'B' else 'b'
    PieceType.ROOK -> if (side == WHITE) 'R' else 'r'
    PieceType.QUEEN -> if (side == WHITE) 'Q' else 'q'
    PieceType.KING -> if (side == WHITE) 'K' else 'k'
    PieceType.MAN, PieceType.DAMKA -> '?'
}
