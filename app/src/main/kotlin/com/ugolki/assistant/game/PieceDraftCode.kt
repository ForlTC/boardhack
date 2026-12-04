package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView

/**
 * Компактный код фигуры для черновика редактора: буква типа и буква стороны
 * ("Pw" — белая пешка, "Db" — чёрная дамка). Нужен, чтобы черновик помнил
 * выбранную в палитре фигуру, а не только расставленные на доске.
 */
internal fun PieceView.toDraftCode(): String =
    "${type.toDraftChar()}${if (side == WHITE) 'w' else 'b'}"

internal fun PieceType.toDraftChar(): Char = when (this) {
    PieceType.MAN -> 'M'
    PieceType.DAMKA -> 'D'
    PieceType.PAWN -> 'P'
    PieceType.KNIGHT -> 'N'
    PieceType.BISHOP -> 'B'
    PieceType.ROOK -> 'R'
    PieceType.QUEEN -> 'Q'
    PieceType.KING -> 'K'
}

/** Разбор кода фигуры; null — код неизвестен или пуст. */
internal fun draftCodeToPiece(code: String?): PieceView? {
    if (code == null || code.length < 2) return null
    val type = when (code[0].uppercaseChar()) {
        'M' -> PieceType.MAN
        'D' -> PieceType.DAMKA
        'P' -> PieceType.PAWN
        'N' -> PieceType.KNIGHT
        'B' -> PieceType.BISHOP
        'R' -> PieceType.ROOK
        'Q' -> PieceType.QUEEN
        'K' -> PieceType.KING
        else -> return null
    }
    val side = if (code[1].lowercaseChar() == 'b') BLACK else WHITE
    return PieceView(type, side)
}
