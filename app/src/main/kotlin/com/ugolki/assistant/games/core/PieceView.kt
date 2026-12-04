package com.ugolki.assistant.games.core

/**
 * Тип фигуры в терминах UI, общий для всех игр: у уголков только [MAN],
 * у шашек [MAN] и [DAMKA] (дамка), у шахмат — [PAWN]…[KING].
 */
enum class PieceType {
    MAN,
    DAMKA,
    PAWN,
    KNIGHT,
    BISHOP,
    ROOK,
    QUEEN,
    KING,
}

/**
 * Фигура на доске для отрисовки: тип и сторона. Сторона — константа
 * движка (WHITE = 0, BLACK = 1), единая для всех игр. Пустая клетка — null.
 */
data class PieceView(
    val type: PieceType,
    val side: Int,
)
