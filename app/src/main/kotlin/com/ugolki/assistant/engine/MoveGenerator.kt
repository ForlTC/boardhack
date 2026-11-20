package com.ugolki.assistant.engine

/**
 * Ход в уголках.
 *
 * [path] — полная цепочка клеток, включая исходную: для шага `[from, to]`,
 * для прыжка `[from, ..., to]`. Поиску важны только from/to; путь нужен
 * для отображения и голосового озвучивания.
 */
data class Move(val from: Int, val to: Int, val path: List<Int> = emptyList()) {

    fun toNotation(): String {
        val fCol = 'a' + (from % 8)
        val fRow = 1 + (from / 8)
        val tCol = 'a' + (to % 8)
        val tRow = 1 + (to / 8)
        return "$fCol$fRow-$tCol$tRow"
    }

    fun toNumericNotation(): String {
        // Координаты для пользователя: строка 1..8 (снизу вверх), колонка 1..8 (слева направо)
        val fRow = 1 + (from / 8)
        val fCol = 1 + (from % 8)
        val tRow = 1 + (to / 8)
        val tCol = 1 + (to % 8)
        return "$fRow $fCol -> $tRow $tCol"
    }
}

/** Ход в компактном виде: младшие 6 бит — from, следующие 6 — to. */
fun encodeMove(from: Int, to: Int): Int = from or (to shl 6)

fun decodeFrom(move: Int): Int = move and 63

fun decodeTo(move: Int): Int = (move ushr 6) and 63

/**
 * Генератор упакованных ходов для поиска.
 *
 * В отличие от [MoveGenerator.generateLegalMoves] не строит путь и не
 * создаёт объекты. Экземпляр хранит рабочие массивы и не потокобезопасен:
 * у каждого поиска он свой.
 */
class PackedMoveGenerator {
    private val seen = IntArray(TOTAL_SQUARES)
    private val queue = IntArray(TOTAL_SQUARES)
    private var stamp = 0

    fun generate(board: Board, side: Int, out: IntArray): Int {
        val myMan = manOf(side)
        var count = 0

        for (from in 0 until TOTAL_SQUARES) {
            if (board.get(from) != myMan) continue

            for (dir in 0..3) {
                val to = NEIGHBOR[from * 4 + dir]
                if (to >= 0 && board.get(to) == EMPTY) {
                    if (count >= out.size) overflow()
                    out[count++] = encodeMove(from, to)
                }
            }

            if (stamp == Int.MAX_VALUE) {
                seen.fill(0)
                stamp = 0
            }
            stamp++
            seen[from] = stamp
            queue[0] = from
            var head = 0
            var tail = 1

            val man = board.get(from)
            board.set(from, EMPTY)
            while (head < tail) {
                val sq = queue[head++]
                for (dir in 0..3) {
                    val over = NEIGHBOR[sq * 4 + dir]
                    if (over < 0 || board.get(over) == EMPTY) continue

                    val land = NEIGHBOR[over * 4 + dir]
                    if (land < 0 || board.get(land) != EMPTY || seen[land] == stamp) continue

                    seen[land] = stamp
                    queue[tail++] = land
                    if (count >= out.size) overflow()
                    out[count++] = encodeMove(from, land)
                }
            }
            board.set(from, man)
        }

        return count
    }

    private fun overflow(): Nothing =
        throw IllegalStateException("move buffer overflow: more than ${MoveGenerator.MAX_MOVES} moves")
}

object MoveGenerator {

    /** Верхняя граница числа ходов; совпадает с эталоном. */
    const val MAX_MOVES = 1024

    /**
     * Все легальные ходы стороны.
     *
     * Шаг — на любую из четырёх ортогональных свободных клеток.
     * Прыжок — через соседнюю шашку любого цвета на свободную клетку за ней.
     * Цепочка прыжков обходится BFS: шашка на время обхода снимается с
     * исходной клетки, поэтому через неё нельзя перепрыгнуть и на неё нельзя
     * вернуться. Каждая клетка приземления попадает в список ровно один раз,
     * с кратчайшим путём.
     */
    fun generateLegalMoves(board: Board, side: Int): List<Move> {
        val myMan = manOf(side)
        val moves = mutableListOf<Move>()

        val seen = IntArray(TOTAL_SQUARES)
        val parent = IntArray(TOTAL_SQUARES)
        val queue = IntArray(TOTAL_SQUARES)
        var stamp = 0

        for (from in 0 until TOTAL_SQUARES) {
            if (board.get(from) != myMan) continue

            // Шаги во все четыре стороны, включая назад.
            for (dir in 0..3) {
                val to = NEIGHBOR[from * 4 + dir]
                if (to >= 0 && board.get(to) == EMPTY) {
                    moves.add(Move(from, to, listOf(from, to)))
                }
            }

            // Прыжки: обход в ширину по клеткам приземления.
            stamp++
            seen[from] = stamp
            parent[from] = -1
            queue[0] = from
            var head = 0
            var tail = 1

            val man = board.get(from)
            board.set(from, EMPTY)
            while (head < tail) {
                val sq = queue[head++]
                for (dir in 0..3) {
                    val over = NEIGHBOR[sq * 4 + dir]
                    if (over < 0 || board.get(over) == EMPTY) continue

                    val land = NEIGHBOR[over * 4 + dir]
                    if (land < 0 || board.get(land) != EMPTY || seen[land] == stamp) continue

                    seen[land] = stamp
                    parent[land] = sq
                    queue[tail++] = land
                    moves.add(Move(from, land, buildPath(from, land, parent)))
                }
            }
            board.set(from, man)
        }

        return moves
    }

    private fun buildPath(from: Int, to: Int, parent: IntArray): List<Int> {
        val reversed = ArrayList<Int>(8)
        var sq = to
        while (sq != from) {
            reversed.add(sq)
            sq = parent[sq]
        }
        reversed.add(from)
        reversed.reverse()
        return reversed
    }
}
