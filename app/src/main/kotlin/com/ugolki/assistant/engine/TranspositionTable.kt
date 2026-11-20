package com.ugolki.assistant.engine

const val TT_EXACT = 1
const val TT_LOWER = 2
const val TT_UPPER = 3

/** 2^16 записей: примерно 1.25 МБ, разумно для телефона. */
const val DEFAULT_TT_BITS = 16

private const val GENERATION_MASK = 0x3F_FFFF

/**
 * Zobrist-ключ позиции с учётом стороны и номера полухода: правила 40/160
 * полуходов читают счётчик, поэтому одно и то же расположение шашек на
 * разных полуходах — разные состояния.
 */
private fun positionKey(boardKey: Long, side: Int, ply: Int): Long {
    val sideKey = if (side == WHITE) 0x243F6A8885A308D3L else 0x13198A2E03707344L
    return mix64(boardKey xor sideKey xor (ply.toLong() * -0x61C8864680B583EBL))
}

private fun mix64(value: Long): Long {
    var z = value
    z = (z xor (z ushr 30)) * -0x40A7B892E31B1A47L
    z = (z xor (z ushr 27)) * -0x6B2FB644ECCEEE15L
    return z xor (z ushr 31)
}

private fun scoreToTT(score: Int, ply: Int): Int = when {
    score >= MATE_BOUND -> score + ply
    score <= -MATE_BOUND -> score - ply
    else -> score
}

private fun scoreFromTT(stored: Int, ply: Int): Int = when {
    stored >= MATE_BOUND -> stored - ply
    stored <= -MATE_BOUND -> stored + ply
    else -> stored
}

/**
 * Транспозиционная таблица на массивах без объектов.
 *
 * Запись хранит полный 64-битный ключ позиции, поэтому коллизия не может
 * вернуть чужую оценку или ход. `info = depth | flag << 8 | generation << 10`;
 * `info == 0` означает пустую запись. Замена сохраняет более глубокую
 * запись текущего поиска, всё остальное перезаписывается.
 */
class TranspositionTable(
    private val bits: Int = DEFAULT_TT_BITS,
) {
    init {
        require(bits in 1..30) { "TT bits must be in 1..30, got $bits" }
    }

    private val entries: Int = 1 shl bits
    private val mask: Int = entries - 1
    private val keys = LongArray(entries)
    private val info = IntArray(entries)
    private val scores = IntArray(entries)
    private val moves = IntArray(entries)
    private var generation: Int = 0

    var probes: Long = 0L
        private set
    var hits: Long = 0L
        private set

    fun resetStats() {
        probes = 0L
        hits = 0L
    }

    fun newGeneration() {
        generation = (generation + 1) and GENERATION_MASK
    }

    fun clear() {
        keys.fill(0L)
        info.fill(0)
        scores.fill(0)
        moves.fill(0)
        generation = 0
        resetStats()
    }

    fun base(key: Long): Int = (mix64(key) ushr (64 - bits)).toInt() and mask

    fun recordProbe(hit: Boolean) {
        probes++
        if (hit) hits++
    }

    fun matches(base: Int, key: Long): Boolean =
        keys[base] == key && info[base] != 0

    fun depth(base: Int): Int = info[base] and 0xFF

    fun flag(base: Int): Int = (info[base] ushr 8) and 3

    fun score(base: Int): Int = scores[base]

    fun move(base: Int): Int = moves[base]

    fun store(
        base: Int,
        key: Long,
        depth: Int,
        flag: Int,
        score: Int,
        move: Int,
    ) {
        val storedDepth = depth.coerceAtMost(0xFF)
        val oldInfo = info[base]
        if (oldInfo != 0 && keys[base] != key) {
            val oldGeneration = oldInfo ushr 10
            val oldDepth = oldInfo and 0xFF
            if (oldGeneration == generation && oldDepth > storedDepth) return
        }
        keys[base] = key
        info[base] = storedDepth or (flag shl 8) or (generation shl 10)
        scores[base] = score
        moves[base] = move
    }

    fun keyOf(boardKey: Long, side: Int, ply: Int): Long =
        positionKey(boardKey, side, ply)

    fun scoreToTable(score: Int, ply: Int): Int = scoreToTT(score, ply)

    fun scoreFromTable(score: Int, ply: Int): Int = scoreFromTT(score, ply)
}
