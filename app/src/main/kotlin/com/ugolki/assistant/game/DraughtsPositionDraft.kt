package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.draughts.DraughtsVariants

/**
 * Черновик позиции шашек для редактора (только 8×8).
 *
 * Клетки — в канонических координатах движка, доска рисуется из рамки
 * пользователя. Нумерация полей у всех поддерживаемых 8×8 вариантов
 * одинаковая (b8, d8, f8, h8, a7, …), поэтому FEN собирается одной
 * таблицей [DRAUGHTS_8X8_SQUARE_NAMES].
 */
data class DraughtsPositionDraft(
    val cells: List<PieceView?> = List(64) { null },
    val placing: PieceView = PieceView(PieceType.MAN, WHITE),
    val userSide: Int = WHITE,
    val sideToMove: Int = WHITE,
    val variant: String = DraughtsVariants.DEFAULT,
    val mirrorEnabled: Boolean = false,
) {

    /**
     * Сериализация черновика в строку для DataStore: клетки, сторона, первый
     * ход, вариант, зеркало и выбранная фигура. Старые строки (без кода
     * фигуры) читаются с прежними значениями.
     */
    fun serialize(): String {
        val cellTokens = cells.map { piece ->
            if (piece == null) "." else "${sideChar(piece.side)}${typeChar(piece.type)}"
        }
        return cellTokens.joinToString(",") +
            "|$userSide|$sideToMove|$variant|${if (mirrorEnabled) 1 else 0}" +
            "|${placing.toDraftCode()}"
    }

    private fun sideChar(side: Int): Char = if (side == WHITE) 'w' else 'b'
    private fun typeChar(type: PieceType): Char = if (type == PieceType.DAMKA) 'K' else 'M'

    companion object {
        /** Восстанавливает черновик из строки, полученной в [serialize]. */
        fun deserialize(data: String): DraughtsPositionDraft {
            val parts = data.split("|")
            val cellPart = parts.firstOrNull() ?: ""
            val userSide = parts.getOrNull(1)?.toIntOrNull() ?: WHITE
            val sideToMove = parts.getOrNull(2)?.toIntOrNull() ?: WHITE
            val variant = parts.getOrNull(3) ?: DraughtsVariants.DEFAULT
            val mirrorEnabled = parts.getOrNull(4)?.toIntOrNull() == 1
            val placing = draftCodeToPiece(parts.getOrNull(5))
            val cellTokens = cellPart.split(",").map { it.trim() }
            val cells = cellTokens.mapIndexed { index, token ->
                when {
                    token.isEmpty() || token == "." -> null
                    else -> {
                        val side = if (token.first() == 'w') WHITE else BLACK
                        val type = if (token.length > 1 && token[1] == 'K') PieceType.DAMKA else PieceType.MAN
                        PieceView(type, side)
                    }
                }
            }.take(64)
            val paddedCells = cells + List(64 - cells.size) { null }
            return DraughtsPositionDraft(
                cells = paddedCells,
                placing = placing ?: PieceView(PieceType.MAN, WHITE),
                userSide = userSide,
                sideToMove = sideToMove,
                variant = variant,
                mirrorEnabled = mirrorEnabled,
            )
        }
    }

    val seat: Seat
        get() = Seat.of(if (userSide == BLACK) Seat.BLACK else Seat.WHITE, flipped = false)

    /** Тёмная клетка: сумма файла и горизонтали чётная. */
    fun isDark(engineSq: Int): Boolean =
        (engineSq % 8 + engineSq / 8) % 2 == 0

    /** Ставит/убирает фигуру; при зеркале добавляет противоположную фигуру на зеркальную клетку (по горизонтали, со сдвигом на столбец). */
    fun place(userSq: Int, seat: Seat = this.seat): DraughtsPositionDraft {
        if (userSq !in 0 until 64) return this
        val engineSq = seat.toEngine(userSq)
        if (!isDark(engineSq)) return this
        val next = if (cells[engineSq] == placing) null else placing
        val newCells = cells.toMutableList().also { it[engineSq] = next }

        if (mirrorEnabled) {
            val mirror = verticalMirror(engineSq)
            newCells[mirror] = if (next != null) PieceView(next.type, opposite(next.side)) else null
        }
        return copy(cells = newCells)
    }

    fun clearPieces(): DraughtsPositionDraft = copy(cells = List(64) { null })

    fun setPlacing(piece: PieceView): DraughtsPositionDraft = copy(placing = piece)

    fun setUserSide(side: Int): DraughtsPositionDraft = copy(userSide = side)

    fun setSideToMove(side: Int): DraughtsPositionDraft = copy(sideToMove = side)

    fun setVariant(id: String): DraughtsPositionDraft = copy(variant = id)

    /** Включает/выключает зеркальную расстановку; при включении отзеркаливает текущую позицию. */
    fun setMirrorEnabled(enabled: Boolean): DraughtsPositionDraft {
        if (enabled == mirrorEnabled) return this
        if (!enabled) return copy(mirrorEnabled = false)

        val newCells = cells.toMutableList()
        for (sq in 0 until 64) {
            val piece = newCells[sq]
            if (piece != null) {
                val mirror = verticalMirror(sq)
                newCells[mirror] = PieceView(piece.type, opposite(piece.side))
            }
        }
        return copy(cells = newCells, mirrorEnabled = true)
    }

    /**
     * Отражение по горизонтали в рамке пользователя плюс сдвиг на один
     * столбец: шашечное отражение должно оставаться на тёмной клетке.
     * Превращение — инволюция: двойное отражение возвращает исходную клетку.
     */
    internal fun verticalMirror(sq: Int): Int =
        (7 - sq / 8) * 8 + ((sq % 8) xor 1)

    private fun opposite(side: Int): Int = if (side == WHITE) BLACK else WHITE

    /** FEN py-draughts: `W:W21,22:K8:B1,2`. */
    fun toFen(): String {
        val white = mutableListOf<String>()
        val black = mutableListOf<String>()
        DRAUGHTS_8X8_SQUARE_NAMES.forEachIndexed { index, name ->
            val engineSq = draughtsEngineSquare(name)
            val piece = cells[engineSq] ?: return@forEachIndexed
            val prefix = if (piece.type == PieceType.DAMKA) "K" else ""
            val entry = "$prefix${index + 1}"
            if (piece.side == WHITE) white += entry else black += entry
        }
        return "${if (sideToMove == WHITE) "W" else "B"}" +
            ":W${white.joinToString(",")}:B${black.joinToString(",")}"
    }

    /** null — позицию можно начинать; иначе текст ошибки для UI. */
    fun validationError(
        language: com.ugolki.assistant.i18n.AppLanguage =
            com.ugolki.assistant.i18n.AppLanguage.RU,
    ): String? {
        val en = language == com.ugolki.assistant.i18n.AppLanguage.EN
        if (cells.none { it?.side == WHITE }) {
            return if (en) "Place at least one white piece" else "Поставьте хотя бы одну белую шашку"
        }
        if (cells.none { it?.side == BLACK }) {
            return if (en) "Place at least one black piece" else "Поставьте хотя бы одну чёрную шашку"
        }

        for (sq in 0 until 64) {
            val piece = cells[sq] ?: continue
            if (!isDark(sq)) {
                return if (en) "Pieces can stand on dark squares only" else "Шашки могут стоять только на тёмных клетках"
            }
            if (piece.type == PieceType.MAN) {
                val rank = sq / 8
                if ((piece.side == WHITE && rank == 7) ||
                    (piece.side == BLACK && rank == 0)
                ) {
                    return if (en) {
                        "A piece on the last rank must be a king"
                    } else {
                        "На последней линии шашка должна быть дамкой"
                    }
                }
            }
        }
        return null
    }
}

/** Алгебраические имена тёмных полей 8×8 — как в py-draughts. */
val DRAUGHTS_8X8_SQUARE_NAMES: List<String> = listOf(
    "b8", "d8", "f8", "h8",
    "a7", "c7", "e7", "g7",
    "b6", "d6", "f6", "h6",
    "a5", "c5", "e5", "g5",
    "b4", "d4", "f4", "h4",
    "a3", "c3", "e3", "g3",
    "b2", "d2", "f2", "h2",
    "a1", "c1", "e1", "g1",
)

/** Алгебраическое имя → каноническая клетка движка (0 = a1). */
fun draughtsEngineSquare(name: String): Int {
    val file = name[0] - 'a'
    val rank = name.substring(1).toInt() - 1
    return rank * 8 + file
}
