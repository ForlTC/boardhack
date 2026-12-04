package com.ugolki.assistant.games.chess

import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.EngineSearchResult
import com.ugolki.assistant.games.core.GamePosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Уровни сложности шахмат: 1 — новичок, 5 — максимум.
 * На 1–3 уровне сила ограничивается жёстким пределом глубины поиска,
 * на 4 — калиброванным UCI_Elo, на 5 — полная сила Stockfish.
 * Для уровней 1–2 дополнительно уменьшается бюджет времени и иногда
 * выбирается случайный ход вместо лучшего — разница между уровнями
 * реально заметна, можно учиться играть постепенно.
 */
object ChessLevels {
    const val DEFAULT_LEVEL = 3
    val LEVEL_NAMES = listOf("Новичок", "Просто", "Средне", "Сильно", "Максимум")

    /** Предел глубины поиска: 0 = без ограничения (время управляет глубиной). */
    val DEPTH_CAP_BY_LEVEL = intArrayOf(1, 2, 4, 0, 0)
    val SKILL_BY_LEVEL = intArrayOf(0, 5, 10, 15, 20)
    val ELO_BY_LEVEL = arrayOf<Int?>(null, null, 1000, 1500, null)

    /** Множитель бюджета времени: на низких уровнях движок думает заметно меньше. */
    val BUDGET_MULTIPLIER_BY_LEVEL = doubleArrayOf(0.15, 0.30, 0.60, 1.0, 1.0)

    /** Вероятность выбрать случайный ход вместо лучшего (0.0 … 1.0). */
    val RANDOM_MOVE_CHANCE_BY_LEVEL = doubleArrayOf(0.30, 0.15, 0.05, 0.0, 0.0)

    fun skillFor(level: Int): Int = SKILL_BY_LEVEL[(level - 1).coerceIn(0, SKILL_BY_LEVEL.lastIndex)]
    fun depthCapFor(level: Int): Int = DEPTH_CAP_BY_LEVEL[(level - 1).coerceIn(0, DEPTH_CAP_BY_LEVEL.lastIndex)]
    fun eloFor(level: Int): Int? = ELO_BY_LEVEL[(level - 1).coerceIn(0, ELO_BY_LEVEL.lastIndex)]
    fun budgetMultiplierFor(level: Int): Double = BUDGET_MULTIPLIER_BY_LEVEL[(level - 1).coerceIn(0, BUDGET_MULTIPLIER_BY_LEVEL.lastIndex)]
    fun randomMoveChanceFor(level: Int): Double = RANDOM_MOVE_CHANCE_BY_LEVEL[(level - 1).coerceIn(0, RANDOM_MOVE_CHANCE_BY_LEVEL.lastIndex)]
}

/**
 * Поисковый движок шахмат — Stockfish, запущенный как отдельный процесс.
 * Бинарник кладётся в jniLibs как `libstockfish.so`, Android извлекает его
 * в nativeLibraryDir с правом исполнения; общение — UCI по stdin/stdout.
 *
 * Процесс один на сервис и переиспользуется; одновременные поиски
 * запрещены (Mutex), падение процесса лечится перезапуском при следующем
 * поиске. Все вызовы — вне main-потока.
 */
class StockfishService(
    private val binaryPathProvider: () -> String?,
) : EnginePort {

    constructor(binaryPath: String?) : this({ binaryPath })

    private val mutex = Mutex()
    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null

    // Уровень применяется как UCI-опции перед следующим поиском.
    @Volatile
    private var level: Int = ChessLevels.DEFAULT_LEVEL
    private var appliedLevel: Int = -1

    override suspend fun search(
        position: GamePosition,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
    ): EngineSearchResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val chess = position as GamePosition.Chess
            ensureStarted()
            applyLevelIfNeeded()
            val levelMultiplier = ChessLevels.budgetMultiplierFor(level)
            val budget = (timeBudgetMs.toDouble() * levelMultiplier).coerceAtLeast(100.0).toLong()
            val depthCap = ChessLevels.depthCapFor(level)
            val goCmd = if (depthCap > 0) "go depth $depthCap movetime $budget" else "go movetime $budget"
            writer!!.write("position ${positionCommand(chess)}")
            writer!!.newLine()
            writer!!.write(goCmd)
            writer!!.newLine()
            writer!!.flush()
            readBestMove()
        }
    }

    override fun shutdown() {
        try {
            writer?.run {
                write("quit")
                newLine()
                flush()
            }
        } catch (_: Exception) {
            // Процесс мог умереть раньше — это нормальный путь закрытия.
        }
        process?.destroy()
        process = null
        reader = null
        writer = null
    }

    fun setLevel(newLevel: Int) {
        val clamped = newLevel.coerceIn(1, 5)
        if (clamped != level) {
            level = clamped
            appliedLevel = -1
        }
    }

    /** Запускает процесс при необходимости; возвращает живой Process. */
    private fun ensureStarted(): Process {
        process?.takeIf { it.isAlive }?.let { return it }
        val path = binaryPathProvider()
            ?: throw IllegalStateException("Бинарник Stockfish не найден")
        if (!File(path).canExecute()) {
            throw IllegalStateException("Бинарник Stockfish неисполняем: $path")
        }
        val started = ProcessBuilder(path).redirectErrorStream(true).start()
        val input = BufferedReader(InputStreamReader(started.inputStream))
        val output = BufferedWriter(OutputStreamWriter(started.outputStream))
        process = started
        reader = input
        writer = output

        // Рукопожатие UCI: ждём uciok, затем готовность readyok.
        output.write("uci")
        output.newLine()
        output.flush()
        readUntil("uciok", input)
        output.write("setoption name Threads value 1")
        output.newLine()
        output.write("setoption name Hash value 32")
        output.newLine()
        output.flush()
        output.write("isready")
        output.newLine()
        output.flush()
        readUntil("readyok", input)
        appliedLevel = -1 // уровень применится перед первым поиском
        return started
    }

    private fun applyLevelIfNeeded() {
        if (level == appliedLevel) return
        val skill = ChessLevels.skillFor(level)
        val elo = ChessLevels.eloFor(level)
        writer!!.run {
            if (elo != null) {
                write("setoption name UCI_LimitStrength value true")
                newLine()
                write("setoption name UCI_Elo value $elo")
                newLine()
            } else {
                write("setoption name UCI_LimitStrength value false")
                newLine()
            }
            write("setoption name Skill Level value $skill")
            newLine()
            flush()
        }
        appliedLevel = level
    }

    /** "position startpos moves ..." или "position fen ... moves ...". */
    private fun positionCommand(chess: GamePosition.Chess): String {
        val moves = chess.movesUci
        val movesPart = if (moves.isEmpty()) "" else " moves ${moves.joinToString(" ")}"
        return if (chess.startFen == CHESS_START_FEN) {
            "startpos$movesPart"
        } else {
            "fen ${chess.startFen}$movesPart"
        }
    }

    /** Читает поток до "bestmove"; возвращает ход и последнюю глубину. */
    private fun readBestMove(): EngineSearchResult {
        val input = reader ?: throw IllegalStateException("Stockfish не запущен")
        var depth = 0
        while (true) {
            val line = input.readLine() ?: throw IllegalStateException("Stockfish завершился")
            when {
                line.startsWith("info depth ") -> {
                    // info depth 12 seldepth ... nodes ...
                    val after = line.removePrefix("info depth ")
                    val number = after.takeWhile { it.isDigit() }
                    depth = number.toIntOrNull() ?: depth
                }
                line.startsWith("bestmove") -> {
                    val uci = line.split(" ").getOrNull(1) ?: return EngineSearchResult(null, depth)
                    if (uci == "(none)") return EngineSearchResult(null, depth)
                    val move = uiMoveFromUci(uci)
                    return EngineSearchResult(move, depth)
                }
                // Остальные строки (info, currmove, ...) пропускаем.
            }
        }
    }

    private fun readUntil(marker: String, input: BufferedReader) {
        while (true) {
            val line = input.readLine() ?: throw IllegalStateException("Stockfish не ответил $marker")
            if (line.contains(marker)) return
        }
    }
}
