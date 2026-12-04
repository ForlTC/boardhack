package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.TOTAL_SQUARES
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.engine.turned

/**
 * Черновик расстановки в редакторе позиции.
 *
 * Клетки хранятся в системе координат пользователя: индекс 0 — нижний левый
 * угол (a1), 63 — верхний правый (h8). Нижняя половина (0..31) всегда
 * принадлежит пользователю, верхняя (32..63) — сопернику.
 *
 * Цвет пользователя не выбирается отдельно: им становится цвет первой
 * шашки, поставленной в нижнюю половину. После этого в нижней половине можно
 * ставить только этот цвет, а в верхней — только противоположный. Цель
 * каждой стороны — зеркало её собственных шашек в противоположном углу.
 */
data class PositionDraft(
    val cells: List<Int> = List(TOTAL_SQUARES) { EMPTY },
    val placingPiece: Int = WHITE_MAN,
    val mirrorEnabled: Boolean = false,
) {

    /** Сериализация черновика в строку для DataStore: клетки, фигура под курсором, зеркало. */
    fun serialize(): String {
        return cells.joinToString(",") + "|$placingPiece|${if (mirrorEnabled) 1 else 0}"
    }

    companion object {
        /** Восстанавливает черновик из строки, полученной в [serialize]. */
        fun deserialize(data: String): PositionDraft {
            val parts = data.split("|")
            val cellPart = parts.firstOrNull() ?: ""
            val cells = cellPart.split(",").mapNotNull { it.trim().toIntOrNull() }
                .take(TOTAL_SQUARES)
            val paddedCells = cells + List(TOTAL_SQUARES - cells.size) { EMPTY }
            val placingPiece = parts.getOrNull(1)?.toIntOrNull() ?: WHITE_MAN
            val mirrorEnabled = parts.getOrNull(2)?.toIntOrNull() == 1
            return PositionDraft(
                cells = paddedCells,
                placingPiece = placingPiece,
                mirrorEnabled = mirrorEnabled,
            )
        }
    }

    init {
        require(cells.size == TOTAL_SQUARES) {
            "expected $TOTAL_SQUARES squares, got ${cells.size}"
        }
        require(placingPiece == WHITE_MAN || placingPiece == BLACK_MAN) {
            "unknown piece $placingPiece"
        }
    }

    /** Цвет шашек в нижней половине — цвет, за который играет пользователь. */
    val userPiece: Int? get() = halfPiece(lower = true)

    /** Цвет шашек в верхней половине — цвет соперника. */
    val opponentPiece: Int? get() = halfPiece(lower = false)

    /** Сторона пользователя; null, пока он не поставил ни одной шашки. */
    val userSeat: Seat? get() = when (userPiece) {
        WHITE_MAN -> Seat.WHITE
        BLACK_MAN -> Seat.BLACK
        else -> null
    }

    val hasUserPieces: Boolean get() = userPiece != null

    /** Клетки нижней половины, занятые пользователем (координаты пользователя). */
    fun userCells(): Set<Int> = halfCells(lower = true)

    /** Клетки верхней половины, занятые соперником. */
    fun opponentCells(): Set<Int> = halfCells(lower = false)

    /**
     * Целевые клетки белых шашек — зеркало клеток, где они стоят.
     * Подсветка зависит от цвета шашек, а не от того, чьи они.
     */
    val whiteTargetCells: Set<Int> get() = pieceTargets(WHITE_MAN)

    /** Целевые клетки чёрных шашек — зеркало клеток, где они стоят. */
    val blackTargetCells: Set<Int> get() = pieceTargets(BLACK_MAN)

    /** Цели шашек пользователя (какой бы цвет он ни играл). */
    val userTargetCells: Set<Int>
        get() = when (userPiece) {
            WHITE_MAN -> whiteTargetCells
            BLACK_MAN -> blackTargetCells
            else -> emptySet()
        }

    private fun pieceTargets(piece: Int): Set<Int> =
        (0 until TOTAL_SQUARES)
            .filter { cells[it] == piece }
            .mapTo(mutableSetOf()) { turned(it) }

    fun setPlacingPiece(piece: Int): PositionDraft {
        require(piece == WHITE_MAN || piece == BLACK_MAN) { "unknown piece $piece" }
        if (mirrorEnabled) {
            val user = userPiece
            if (user != null && piece != user) return this
        }
        return copy(placingPiece = piece)
    }

    /**
     * Включает строгую зеркальную расстановку: все шашки соперника
     * заменяются точным зеркалом шашек пользователя. Выключение оставляет
     * текущую позицию и разрешает редактировать стороны независимо.
     */
    fun setMirrorEnabled(enabled: Boolean): PositionDraft {
        if (enabled == mirrorEnabled) return this
        if (!enabled) return copy(mirrorEnabled = false)

        val newCells = cells.toMutableList()
        for (sq in TOTAL_SQUARES / 2 until TOTAL_SQUARES) {
            newCells[sq] = EMPTY
        }

        val user = halfPiece(lower = true)
        if (user != null) {
            for (sq in 0 until TOTAL_SQUARES / 2) {
                if (newCells[sq] == user) {
                    newCells[turned(sq)] = opposite(user)
                }
            }
        }
        return copy(
            cells = newCells,
            placingPiece = user ?: placingPiece,
            mirrorEnabled = true,
        )
    }

    /**
     * Обрабатывает тап по клетке в координатах пользователя.
     *
     * Пользователь ставит свои шашки только в нижнюю половину, соперник —
     * только в верхнюю. Цвет пользователя задаёт первая шашка в нижней
     * половине; после этого цвета половин фиксированы.
     */
    fun toggleSquare(userSq: Int): PositionDraft {
        require(userSq in 0 until TOTAL_SQUARES) { "square $userSq is off the board" }
        val current = cells[userSq]

        if (current != EMPTY) {
            val newCells = cells.toMutableList()
            newCells[userSq] = EMPTY
            if (mirrorEnabled) {
                newCells[turned(userSq)] = EMPTY
            }
            return copy(cells = newCells)
        }

        val lower = userSq < TOTAL_SQUARES / 2
        if (mirrorEnabled && !lower) return this

        val sameHalf = halfPiece(lower)
        val otherHalf = halfPiece(!lower)
        val allowed = when {
            sameHalf != null -> placingPiece == sameHalf
            otherHalf != null -> placingPiece == opposite(otherHalf)
            else -> true
        }
        if (!allowed) return this

        val newCells = cells.toMutableList()
        newCells[userSq] = placingPiece
        if (mirrorEnabled) {
            newCells[turned(userSq)] = opposite(placingPiece)
        }
        return copy(cells = newCells)
    }

    fun clearPieces(): PositionDraft =
        copy(cells = List(TOTAL_SQUARES) { EMPTY })

    fun canStart(): Boolean {
        val user = userPiece
        val opponent = opponentPiece
        return user != null && opponent != null && user != opponent
    }

    /** Переводит расстановку в канонические координаты движка. */
    fun toBoard(seat: Seat): Board = Board.empty().apply {
        for (sq in cells.indices) {
            set(seat.toEngine(sq), cells[sq])
        }
    }

    /** Правила партии: дом стороны — её шашки, цель — зеркало этого дома. */
    fun toRules(seat: Seat): GameRules = GameRules.customFromBoard(toBoard(seat))

    private fun halfCells(lower: Boolean): Set<Int> {
        val range = halfRange(lower)
        return range.filterTo(mutableSetOf()) { cells[it] != EMPTY }
    }

    private fun halfPiece(lower: Boolean): Int? {
        for (sq in halfRange(lower)) {
            if (cells[sq] != EMPTY) return cells[sq]
        }
        return null
    }

    private fun halfRange(lower: Boolean): IntRange =
        if (lower) 0 until TOTAL_SQUARES / 2 else TOTAL_SQUARES / 2 until TOTAL_SQUARES

    private fun opposite(man: Int): Int =
        if (man == WHITE_MAN) BLACK_MAN else WHITE_MAN
}
