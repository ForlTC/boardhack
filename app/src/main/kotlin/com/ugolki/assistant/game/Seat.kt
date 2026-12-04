package com.ugolki.assistant.game

import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.turned

/**
 * Сторона пользователя и рамка его координат.
 *
 * Каноническая рамка: строка 1 ближе к пользователю, столбец 1 слева,
 * его дом — строки 1-3 / столбцы 1-3. [flipped] поворачивает систему
 * координат на 180°: a1 — правый верхний угол экрана (дом соперника),
 * буквы сверху идут h→a слева направо, цифры справа — 1→8 сверху вниз.
 * Физическая доска и расстановка не меняются — меняются имена клеток,
 * а вместе с ними ввод, озвучка и нотация.
 *
 * Единственные экземпляры — константы [WHITE], [BLACK], [WHITE_FLIPPED],
 * [BLACK_FLIPPED]; сравнение по equals, newInstance нет.
 */
class Seat private constructor(
    val engineSide: Int,
    val flipped: Boolean,
) {

    /** Пользовательская клетка (0-based) -> каноническая клетка движка. */
    fun toEngine(userSq: Int): Int {
        val canonical = if (engineSide == com.ugolki.assistant.engine.WHITE) {
            userSq
        } else {
            turned(userSq)
        }
        return if (flipped) turned(canonical) else canonical
    }

    /** Каноническая клетка движка -> пользовательская клетка (0-based). */
    fun toUser(engineSq: Int): Int {
        val canonical = if (engineSide == com.ugolki.assistant.engine.WHITE) {
            engineSq
        } else {
            turned(engineSq)
        }
        return if (flipped) turned(canonical) else canonical
    }

    fun userRow(engineSq: Int): Int = toUser(engineSq) / 8 + 1

    fun userCol(engineSq: Int): Int = toUser(engineSq) % 8 + 1

    /** Нотация пользователя: буква столбца и номер строки, например `b2`. */
    fun userSquareName(engineSq: Int): String {
        val userSq = toUser(engineSq)
        val file = 'a' + (userSq % 8)
        val rank = userSq / 8 + 1
        return "$file$rank"
    }

    /**
     * Клетка пользовательской рамки для визуальной ячейки доски.
     * [visualRow] 0 — верхняя строка экрана, [visualCol] 0 — левая.
     */
    fun userSqAt(visualRow: Int, visualCol: Int): Int =
        if (flipped) visualRow * 8 + (7 - visualCol) else (7 - visualRow) * 8 + visualCol

    /** Буква столбца над визуальной колонкой. */
    fun fileLabel(visualCol: Int): Char = if (flipped) 'h' - visualCol else 'a' + visualCol

    /** Номер строки у визуального ряда. */
    fun rankLabel(visualRow: Int): Int = if (flipped) visualRow + 1 else 8 - visualRow

    /** Перевёрнутая рамка: буквы сверху, цифры справа. */
    val labelsFlipped: Boolean get() = flipped

    override fun equals(other: Any?): Boolean =
        other is Seat && other.engineSide == engineSide && other.flipped == flipped

    override fun hashCode(): Int = engineSide * 2 + if (flipped) 1 else 0

    override fun toString(): String =
        (if (engineSide == com.ugolki.assistant.engine.WHITE) "WHITE" else "BLACK") +
            if (flipped) "_FLIPPED" else ""

    companion object {
        /** Обычная рамка: a1 — нижний левый угол (дом пользователя). */
        val WHITE = Seat(com.ugolki.assistant.engine.WHITE, flipped = false)

        /** Обычная рамка для игры чёрными. */
        val BLACK = Seat(com.ugolki.assistant.engine.BLACK, flipped = false)

        /** Белыми, доска «к противнику»: a1 — правый верхний угол экрана. */
        val WHITE_FLIPPED = Seat(com.ugolki.assistant.engine.WHITE, flipped = true)

        /** Чёрными, доска «к противнику». */
        val BLACK_FLIPPED = Seat(com.ugolki.assistant.engine.BLACK, flipped = true)

        /** Сторона [base] в перевёрнутой или обычной рамке. */
        fun of(base: Seat, flipped: Boolean): Seat = when (base.engineSide) {
            com.ugolki.assistant.engine.WHITE -> if (flipped) WHITE_FLIPPED else WHITE
            else -> if (flipped) BLACK_FLIPPED else BLACK
        }

        /** Все четыре рамки — для перебора в тестах. */
        val all: List<Seat> = listOf(WHITE, BLACK, WHITE_FLIPPED, BLACK_FLIPPED)
    }
}
