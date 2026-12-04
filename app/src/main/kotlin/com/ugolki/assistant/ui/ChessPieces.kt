package com.ugolki.assistant.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.ugolki.assistant.R
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType

/**
 * Шахматная фигура — единая точка отрисовки для доски и палитры редактора
 * позиций. Набор один: векторные фигуры JohnPablok's improved Cburnett
 * (CC BY-SA 3.0, `res/drawable/chess_piece_*`).
 *
 * Модификатор приходит от вызывающего кода (на доске — fillMaxSize(0.92f)),
 * поэтому размеры клеток и доски зависят только от доски.
 */
@Composable
fun ChessPieceIcon(
    pieceType: PieceType,
    side: Int,
    modifier: Modifier = Modifier,
) {
    val res = chessPieceDrawable(pieceType, side) ?: return
    Image(
        painter = painterResource(id = res),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}

/** Ресурс-вектор фигуры набора Cburnett; null для нешахматных типов. */
@DrawableRes
private fun chessPieceDrawable(pieceType: PieceType, side: Int): Int? {
    val white = side == WHITE
    return when (pieceType) {
        PieceType.KING -> if (white) R.drawable.chess_piece_king_white else R.drawable.chess_piece_king_black
        PieceType.QUEEN -> if (white) R.drawable.chess_piece_queen_white else R.drawable.chess_piece_queen_black
        PieceType.ROOK -> if (white) R.drawable.chess_piece_rook_white else R.drawable.chess_piece_rook_black
        PieceType.BISHOP -> if (white) R.drawable.chess_piece_bishop_white else R.drawable.chess_piece_bishop_black
        PieceType.KNIGHT -> if (white) R.drawable.chess_piece_knight_white else R.drawable.chess_piece_knight_black
        PieceType.PAWN -> if (white) R.drawable.chess_piece_pawn_white else R.drawable.chess_piece_pawn_black
        PieceType.MAN, PieceType.DAMKA -> null
    }
}