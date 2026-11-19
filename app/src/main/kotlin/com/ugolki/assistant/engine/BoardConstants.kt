package com.ugolki.assistant.engine

const val WHITE = 0
const val BLACK = 1

const val EMPTY = 0
const val WHITE_MAN = 1
const val BLACK_MAN = 2

fun manOf(side: Int): Int = side + 1
fun opponentOf(side: Int): Int = 1 - side

const val BOARD_SIZE = 8
const val TOTAL_SQUARES = 64
const val HOME_SIZE = 3

// 4 ортогональных направления: LEFT, RIGHT, DOWN, UP
const val LEFT = 0
const val RIGHT = 1
const val DOWN = 2
const val UP = 3

// Клетки доски: 0 = a1 (нижний левый угол), 63 = h8 (верхний правый угол)
// row = sq / 8 (0..7 снизу вверх), col = sq % 8 (0..7 слева направо)
// White home: a1-c3 (sq in cols 0..2, rows 0..2)
// Black home: f6-h8 (sq in cols 5..7, rows 5..7)

val NEIGHBOR: IntArray = buildNeighbors()

private fun buildNeighbors(): IntArray {
    val table = IntArray(TOTAL_SQUARES * 4) { -1 }
    for (sq in 0 until TOTAL_SQUARES) {
        val col = sq % BOARD_SIZE
        val row = sq / BOARD_SIZE
        if (col > 0) table[sq * 4 + LEFT] = sq - 1
        if (col < BOARD_SIZE - 1) table[sq * 4 + RIGHT] = sq + 1
        if (row > 0) table[sq * 4 + DOWN] = sq - 8
        if (row < BOARD_SIZE - 1) table[sq * 4 + UP] = sq + 8
    }
    return table
}

fun turned(sq: Int): Int = 63 - sq

fun isStep(from: Int, to: Int): Boolean {
    val span = kotlin.math.abs(to - from)
    return span == 1 || span == 8
}

val WHITE_HOME: IntArray = intArrayOf(
    0, 1, 2,
    8, 9, 10,
    16, 17, 18
)

val BLACK_HOME: IntArray = intArrayOf(
    45, 46, 47,
    53, 54, 55,
    61, 62, 63
)

// Манхэттенские расстояния до целевых зон
val TARGET_DISTANCE: IntArray = buildTargetDistance()
val CORNER_DISTANCE: IntArray = buildCornerDistance()

private fun buildTargetDistance(): IntArray {
    val table = IntArray(TOTAL_SQUARES)
    for (sq in 0 until TOTAL_SQUARES) {
        val col = sq % BOARD_SIZE
        val row = sq / BOARD_SIZE
        // Target for White is Black home (cols 5..7, rows 5..7)
        val dCol = if (col < 5) 5 - col else 0
        val dRow = if (row < 5) 5 - row else 0
        table[sq] = dCol + dRow
    }
    return table
}

private fun buildCornerDistance(): IntArray {
    val table = IntArray(TOTAL_SQUARES)
    for (sq in 0 until TOTAL_SQUARES) {
        val col = sq % BOARD_SIZE
        val row = sq / BOARD_SIZE
        // Far corner for White is h8 (col 7, row 7)
        table[sq] = (7 - col) + (7 - row)
    }
    return table
}
