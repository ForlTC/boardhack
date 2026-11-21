package com.ugolki.assistant.game

import com.ugolki.assistant.engine.turned

/**
 * Сторона, за которую играет пользователь.
 *
 * Система координат пользователя всегда одна и та же: строка 1 ближе к нему,
 * столбец 1 — слева, его дом — строки 1-3 / столбцы 1-3. [engineSide] нужен
 * только для перевода в канонические координаты движка.
 */
enum class Seat(val engineSide: Int) {
    WHITE(com.ugolki.assistant.engine.WHITE),
    BLACK(com.ugolki.assistant.engine.BLACK);

    /** Пользовательская клетка (0-based) -> каноническая клетка движка. */
    fun toEngine(userSq: Int): Int = if (this == WHITE) userSq else turned(userSq)

    /** Каноническая клетка движка -> пользовательская клетка (0-based). */
    fun toUser(engineSq: Int): Int = if (this == WHITE) engineSq else turned(engineSq)

    fun userRow(engineSq: Int): Int = toUser(engineSq) / 8 + 1

    fun userCol(engineSq: Int): Int = toUser(engineSq) % 8 + 1

    /** Нотация пользователя: буква столбца и номер строки, например `b2`. */
    fun userSquareName(engineSq: Int): String {
        val userSq = toUser(engineSq)
        val file = 'a' + (userSq % 8)
        val rank = userSq / 8 + 1
        return "$file$rank"
    }
}
