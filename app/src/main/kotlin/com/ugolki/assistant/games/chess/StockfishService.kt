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
 *
 * Сила задаётся единственным механизмом — Skill Level Stockfish, который
 * монотонно растёт от уровня к уровню. Дополнительно уровни 1–3 ограничены
 * глубиной поиска. UCI_Elo не используется: он перекрывал Skill и делал
 * лестницу немонотонной. Случайные ходы и множители бюджета тоже убраны —
 * бюджет времени пользователя передаётся движку как есть.
 */
object ChessLevels {
    const val DEFAULT_LEVEL = 3
    val LEVEL_NAMES = listOf("Новичок", "Просто", "Средне", "Сильно", "Максимум")

    private val LEVEL_NAMES_EN = listOf("Beginner", "Easy", "Medium", "Strong", "Maximum")

    /** Названия уровней на языке интерфейса. */
    fun levelNames(language: com.ugolki.assistant.i18n.AppLanguage): List<String> =
        if (language == com.ugolki.assistant.i18n.AppLanguage.EN) LEVEL_NAMES_EN else LEVEL_NAMES

    /** Предел глубины поиска: 0 = без ограничения (время управляет глубиной). */
    val DEPTH_CAP_BY_LEVEL = intArrayOf(1, 2, 4, 0, 0)
    val SKILL_BY_LEVEL = intArrayOf(0, 5, 10, 15, 20)

    fun skillFor(level: Int): Int = SKILL_BY_LEVEL[(level - 1).coerceIn(0, SKILL_BY_LEVEL.lastIndex)]
    fun depthCapFor(level: Int): Int = DEPTH_CAP_BY_LEVEL[(level - 1).coerceIn(0, DEPTH_CAP_BY_LEVEL.lastIndex)]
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
            val budget = timeBudgetMs.coerceAtLeast(100L)
            val depthCap = ChessLevels.depthCapFor(level)
            val goCmd = if (depthCap > 0) "go depth $depthCap movetime $budget" else "go movetime $budget"
            val out = writer ?: throw IllegalStateException("Stockfish не запущен")
            out.write("position ${positionCommand(chess)}")
            out.newLine()
            out.write(goCmd)
            out.newLine()
            out.flush()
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
        (writer ?: throw IllegalStateException("Stockfish не запущен")).run {
            // Единственный механизм силы — Skill Level. Ослабление по Elo
            // выключено всегда, иначе оно перекрывает Skill.
            write("setoption name UCI_LimitStrength value false")
            newLine()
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
