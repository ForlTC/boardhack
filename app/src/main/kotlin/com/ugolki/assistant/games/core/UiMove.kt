package com.ugolki.assistant.games.core

import com.ugolki.assistant.game.Seat

/**
 * Ход в терминах UI: канонические клетки движка [from]/[to] и полный
 * маршрут [path] (включая клетку-источник). Для шага путь = [from, to];
 * для цепочки взятий шашек — все промежуточные клетки. [promotion] —
 * фигура превращения (шахматы). [pieceType] — тип фигуры, которая ходит
 * (нужно озвучке: «конь би один — фэ три»).
 */
data class UiMove(
    val from: Int,
    val to: Int,
    val path: List<Int>,
    val promotion: PieceType? = null,
    val pieceType: PieceType? = null,
) {
    constructor(from: Int, to: Int) : this(from, to, listOf(from, to))
}

/** Ход в нотации пользователя: `b2 - b4`. */
fun UiMove.toUserNotation(seat: Seat): String =
    "${seat.userSquareName(from)} - ${seat.userSquareName(to)}"
