package com.ugolki.assistant.engine

/**
 * Позиция на доске 8x8.
 *
 * Конструктор без аргументов создаёт пустую доску; стандартную расстановку
 * даёт [initial]. Автозаполнение в init убрано намеренно: иначе нельзя
 * создать пустую доску для тестов и будущего редактора позиций.
 */
class Board(val squares: IntArray) {

    constructor() : this(IntArray(TOTAL_SQUARES))

    constructor(other: Board) : this(other.squares.copyOf())

    fun clone(): Board = Board(this)

    fun clear() {
        squares.fill(EMPTY)
    }

    fun resetStandard() {
        clear()
        for (sq in WHITE_HOME) squares[sq] = WHITE_MAN
        for (sq in BLACK_HOME) squares[sq] = BLACK_MAN
    }

    fun get(sq: Int): Int = squares[sq]

    fun set(sq: Int, piece: Int) {
        squares[sq] = piece
    }

    fun countMan(man: Int): Int {
        var count = 0
        for (piece in squares) {
            if (piece == man) count++
        }
        return count
    }

    fun countMenOn(area: IntArray, man: Int): Int {
        var count = 0
        for (sq in area) {
            if (squares[sq] == man) count++
        }
        return count
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Board) return false
        return squares.contentEquals(other.squares)
    }

    override fun hashCode(): Int = squares.contentHashCode()

    companion object {
        /** Пустая доска 8x8. */
        fun empty(): Board = Board()

        /** Стандартная расстановка: 3x3 в двух противоположных углах. */
        fun initial(): Board = Board().apply { resetStandard() }
    }
}
