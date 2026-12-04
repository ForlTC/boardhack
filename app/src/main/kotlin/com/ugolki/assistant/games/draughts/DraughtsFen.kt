package com.ugolki.assistant.games.draughts

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.UiMove

/**
 * Разбор FEN шашек (PDN-формат py-draughts: "W:W31,32:K8,B1,2") и перевод
 * между нумерацией полей варианта и каноническими клетками движка
 * (0 = a1, низ-лево).
 */
data class DraughtsFenInfo(
    val sideToMove: Int,
    /** Клетка движка → дамка? */
    val whitePieces: Map<Int, Boolean>,
    val blackPieces: Map<Int, Boolean>,
)

/**
 * Соответствие номеров полей варианта клеткам движка. Строится один раз
 * на вариант из алгебраических имён py-draughts ("b8", "c3", ...).
 */
class DraughtsSquareMap(names: List<String>) {

    /** UCI-номер (1..32) → клетка движка (0..63). */
    val numberToEngine = IntArray(names.size) { idx ->
        val name = names[idx].lowercase()
        val file = name[0] - 'a'
        val rank = name.substring(1).toInt() - 1
        rank * 8 + file
    }

    /** Клетка движка → UCI-номер; светлые поля отсутствуют → -1. */
    private val engineToNumber = IntArray(64) { -1 }

    init {
        numberToEngine.forEachIndexed { idx, engineSq ->
            if (engineSq in 0..63) engineToNumber[engineSq] = idx + 1
        }
    }

    fun engineToNumberOrThrow(engineSq: Int): Int {
        val number = engineToNumber[engineSq]
        require(number > 0) { "клетка $engineSq не является полем варианта" }
        return number
    }

    fun numberToEngineOrNull(number: Int): Int? =
        numberToEngine.getOrNull(number - 1)?.takeIf { number >= 1 }
}

/** Разбирает FEN; null — формат не распознан. */
fun parseDraughtsFen(fen: String, squares: DraughtsSquareMap): DraughtsFenInfo? {
    val parts = fen.trim().split(":")
    if (parts.size < 3) return null
    val side = when (parts[0].trim().uppercase()) {
        "W" -> WHITE
        "B" -> BLACK
        else -> return null
    }

    fun parseSection(section: String): Map<Int, Boolean> {
        val pieces = mutableMapOf<Int, Boolean>()
        val body = section.drop(1) // 'W' или 'B'
        if (body.isBlank()) return pieces
        for (entry in body.split(",")) {
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) continue
            val isKing = trimmed.uppercase().startsWith("K")
            val number = trimmed.drop(if (isKing) 1 else 0).toIntOrNull() ?: continue
            val engineSq = squares.numberToEngineOrNull(number) ?: continue
            pieces[engineSq] = isKing
        }
        return pieces
    }

    val white = parseSection(parts[1])
    val black = parseSection(parts[2])
    return DraughtsFenInfo(side, white, black)
}

/** UCI-строка хода → список номеров полей ("4x27x38x15" → [4,27,38,15]). */
fun uciToNumbers(uci: String): List<Int>? {
    val sep = when {
        'x' in uci -> 'x'
        '-' in uci -> '-'
        else -> return null
    }
    return uci.split(sep).map { it.trim().toIntOrNull() ?: return null }
}

/**
 * UCI-строка легального хода → [UiMove] в клетках движка, с типом фигуры
 * из FEN. null — если ход не разобрать или поле вне варианта.
 */
fun draughtsMoveFromUci(
    uci: String,
    squares: DraughtsSquareMap,
    fenInfo: DraughtsFenInfo,
): UiMove? {
    val numbers = uciToNumbers(uci) ?: return null
    val path = numbers.map { squares.numberToEngineOrNull(it) ?: return null }
    val own = if (fenInfo.sideToMove == WHITE) fenInfo.whitePieces else fenInfo.blackPieces
    val isKing = own[path.first()] ?: return null
    return UiMove(
        from = path.first(),
        to = path.last(),
        path = path,
        pieceType = if (isKing) PieceType.DAMKA else PieceType.MAN,
    )
}

/** [UiMove] → UCI-строка в нумерации варианта (для сохранения/повтора). */
fun UiMove.toDraughtsUci(squares: DraughtsSquareMap): String {
    val numbers = path.map { squares.engineToNumberOrThrow(it) }
    val sep = if (path.size > 2) "x" else "-"
    return numbers.joinToString(sep)
}
