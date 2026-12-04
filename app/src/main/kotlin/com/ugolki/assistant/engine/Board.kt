package com.ugolki.assistant.engine

/**
 * Позиция на доске 8x8.
 *
 * Конструктор без аргументов создаёт пустую доску; стандартную расстановку
 * даёт [initial]. Массив клеток закрыт: снаружи позицию читают через [get],
 * [snapshot] и [key], а меняют только через [set]. Так инкрементальный
 * Zobrist-хеш не может разойтись с доской.
 */
class Board private constructor(
    private val squares: IntArray,
) {

    constructor() : this(IntArray(TOTAL_SQUARES))

    constructor(other: Board) : this(other.squares.copyOf())

    /** Инкрементальный хеш позиции; используется транспозиционной таблицей. */
    private var positionKey: Long = 0L
    private var whiteCount: Int = 0
    private var blackCount: Int = 0

    init {
        require(squares.size == TOTAL_SQUARES) {
            "expected $TOTAL_SQUARES squares, got ${squares.size}"
        }
        recompute()
    }

    fun clone(): Board = Board(this)

    /** Копия клеток для тестов, отображения и сохранения позиции. */
    fun snapshot(): IntArray = squares.copyOf()

    fun key(): Long = positionKey

    fun get(sq: Int): Int = squares[sq]

    /**
     * Ставит фигуру на клетку и поддерживает хеш и счётчики в актуальном
     * состоянии. Основной путь поиска — именно этот метод.
     */
    fun set(sq: Int, piece: Int) {
        require(piece == EMPTY || piece == WHITE_MAN || piece == BLACK_MAN) {
            "unknown piece $piece"
        }
        val old = squares[sq]
        if (old == piece) return

        when (old) {
            WHITE_MAN -> whiteCount--
            BLACK_MAN -> blackCount--
        }
        when (piece) {
            WHITE_MAN -> whiteCount++
            BLACK_MAN -> blackCount++
        }
        positionKey = positionKey xor
            ZOBRIST[old * TOTAL_SQUARES + sq] xor
            ZOBRIST[piece * TOTAL_SQUARES + sq]
        squares[sq] = piece
    }

    fun clear() {
        squares.fill(EMPTY)
        positionKey = 0L
        whiteCount = 0
        blackCount = 0
    }

    /** Расставляет шашки по произвольным правилам. */
    fun reset(rules: GameRules) {
        clear()
        for (side in 0..1) {
            val home = rules.home(side)
            val men = minOf(rules.menCount(side), home.size)
            val man = manOf(side)
            for (i in 0 until men) squares[home[i]] = man
        }
        recompute()
    }

    /** Стандартная расстановка: 3x3 в двух противоположных углах. */
    fun resetStandard() {
        reset(GameRules.STANDARD)
    }

    fun countMan(man: Int): Int = when (man) {
        WHITE_MAN -> whiteCount
        BLACK_MAN -> blackCount
        else -> 0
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

    private fun recompute() {
        var key = 0L
        var white = 0
        var black = 0
        for (sq in 0 until TOTAL_SQUARES) {
            val piece = squares[sq]
            if (piece == EMPTY) continue
            key = key xor ZOBRIST[piece * TOTAL_SQUARES + sq]
            if (piece == WHITE_MAN) white++ else black++
        }
        positionKey = key
        whiteCount = white
        blackCount = black
    }

    companion object {
        /** Пустая доска 8x8. */
        fun empty(): Board = Board()

        /** Начальная расстановка по правилам; по умолчанию стандартные 3x3. */
        fun initial(rules: GameRules = GameRules.STANDARD): Board =
            Board().apply { reset(rules) }

        /**
         * Zobrist-ключи: [piece * 64 + sq]. Для EMPTY ключ всегда 0,
         * поэтому его можно не хранить.
         */
        private val ZOBRIST: LongArray = LongArray(3 * TOTAL_SQUARES).also { table ->
            val random = java.util.Random(0x5EED_1234L)
            for (piece in 1..2) {
                for (sq in 0 until TOTAL_SQUARES) {
                    table[piece * TOTAL_SQUARES + sq] = random.nextLong()
                }
            }
        }
    }
}
