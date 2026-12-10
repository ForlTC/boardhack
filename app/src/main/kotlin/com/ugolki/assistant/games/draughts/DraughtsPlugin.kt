package com.ugolki.assistant.games.draughts

import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.EngineSearchResult
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePlugin
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.RulesPresetOption
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.i18n.AppLanguage
import com.ugolki.assistant.voice.userSquareSpeech
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Уровни сложности шашек: пределы глубины SimpleEngine. Замеры на Poco:
 * глубина 4 ≈ 60 мс, 5 ≈ 122 мс, 6 ≈ 234 мс.
 */
object DraughtsLevels {
    /** Предел глубины для уровня 1..5. */
    val DEPTH_BY_LEVEL = intArrayOf(1, 2, 3, 4, 6)

    const val DEFAULT_LEVEL = 3
    val LEVEL_NAMES = listOf("Новичок", "Просто", "Средне", "Сильно", "Максимум")

    private val LEVEL_NAMES_EN = listOf("Beginner", "Easy", "Medium", "Strong", "Maximum")

    /** Названия уровней на языке интерфейса. */
    fun levelNames(language: com.ugolki.assistant.i18n.AppLanguage): List<String> =
        if (language == com.ugolki.assistant.i18n.AppLanguage.EN) LEVEL_NAMES_EN else LEVEL_NAMES

    fun depthFor(level: Int): Int = DEPTH_BY_LEVEL[(level - 1).coerceIn(0, DEPTH_BY_LEVEL.lastIndex)]
}

/**
 * Поисковый движок шашек — SimpleEngine из py-draughts через
 * [DraughtsRulesApi]. Все Python-вызовы идут на один выделенный поток:
 * GIL сериализует их с быстрыми вызовами сессии, а долгий поиск не
 * занимает main-поток. Дополнительно к пределу глубины действует бюджет
 * времени из общих настроек.
 */
class DraughtsEnginePort(
    private val api: DraughtsRulesApi,
    pythonDispatcher: CoroutineDispatcher? = null,
) : EnginePort {

    /** Свой однопоточный исполнитель; внешний диспетчер не закрывается. */
    private val ownedExecutor: ExecutorService? =
        pythonDispatcher?.let { null } ?: Executors.newSingleThreadExecutor { r ->
            Thread(r, "draughts-python")
        }

    private val pythonDispatcher: CoroutineDispatcher =
        pythonDispatcher ?: ownedExecutor!!.asCoroutineDispatcher()

    @Volatile
    private var level: Int = DraughtsLevels.DEFAULT_LEVEL

    override suspend fun search(
        position: GamePosition,
        sideToMove: Int,
        plyCount: Int,
        timeLimitMs: Long,
    ): EngineSearchResult = withContext(pythonDispatcher) {
        val draughts = position as GamePosition.Draughts
        val depth = DraughtsLevels.depthFor(level)
        val raw = api.bestMove(
            fen = draughts.fen,
            variant = draughts.variant,
            depth = depth,
            timeLimitSec = timeLimitMs / 1000.0,
            level = level,
        )
        if (raw.isBlank()) {
            return@withContext EngineSearchResult(move = null, depth = 0)
        }
        // Python отдаёт "uci|completed_depth"; старые/тестовые API — просто uci.
        val parts = raw.split("|", limit = 2)
        val uci = parts[0].trim()
        val reportedDepth = parts.getOrNull(1)?.toIntOrNull() ?: depth
        val squares = DraughtsSquareMap(api.squareNames(draughts.variant))
        val info = parseDraughtsFen(draughts.fen, squares)
        EngineSearchResult(
            move = info?.let { draughtsMoveFromUci(uci, squares, it) },
            depth = reportedDepth,
        )
    }

    fun setLevel(newLevel: Int) {
        level = newLevel.coerceIn(1, 5)
    }

    /** Останавливает Python-поток; вызывается при закрытии ViewModel. */
    override fun shutdown() {
        ownedExecutor?.shutdown()
    }
}

/**
 * Плагин шашек: правила и поиск — py-draughts (GPL-3.0, вендорен) через
 * Chaquopy. Варианты 8×8: русские (основной), бразильские, английские.
 */
class DraughtsPlugin(
    private val api: DraughtsRulesApi,
) : GamePlugin {

    private val enginePort = DraughtsEnginePort(api)

    override val id: GameId = GameId.DRAUGHTS
    override val displayName: String = GameId.DRAUGHTS.displayName()
    override val boardSize: Int = 8
    override val available: Boolean = true

    /** Язык реплик и сообщений; задаётся из GameViewModel. */
    private var language: AppLanguage = AppLanguage.RU

    override fun configureLanguage(language: AppLanguage) {
        this.language = language
    }

    override fun startSession(config: GameStartConfig): GameSessionPort {
        val variant = config.rulesId.takeIf { it in DraughtsVariants.SUPPORTED_8X8 }
            ?: DraughtsVariants.DEFAULT
        return DraughtsSession(
            seat = config.seat,
            variant = variant,
            api = api,
            startFen = config.startFen,
        )
    }

    override suspend fun restoreSession(saved: SavedGameState?): GameSessionPort? =
        DraughtsSession.restore(saved, api)

    override fun engine(): EnginePort = enginePort

    override fun configureLevel(level: Int) {
        enginePort.setLevel(level)
    }

    /** Текстовый ввод шашек: "c3-d4", "c3 d4", цепочки "c3-e5-g7". */
    override fun parseInput(text: String): MoveInput = when (val parsed = DraughtsTextParser.parse(text)) {
        is DraughtsSpokenMove.Route -> MoveInput.Route(parsed.squares)
        is DraughtsSpokenMove.Failure -> MoveInput.Failure(ParseError.UNKNOWN_TOKEN)
    }

    override fun parseErrorMessage(error: ParseError): String = when (error) {
        ParseError.EMPTY -> if (language == AppLanguage.EN) {
            "Enter a move, for example c3 d4"
        } else {
            "Введите ход, например c3 d4"
        }
        else -> if (language == AppLanguage.EN) {
            "Could not understand the move. Example: c3 d4 or c3 e5 g7"
        } else {
            "Не понял ход. Пример: c3 d4 или c3 e5 g7"
        }
    }

    /**
     * Озвучка хода: шаг — «си три — е пять», цепочка — все поля подряд,
     * дамка — со словом «дамка».
     */
    override fun moveSpeechText(move: UiMove, seat: Seat): String {
        val prefix = if (move.pieceType == PieceType.DAMKA) {
            if (language == AppLanguage.EN) "king " else "дамка "
        } else {
            ""
        }
        val route = move.path.map { userSquareSpeech(seat.toUser(it), language) }
        return prefix + route.joinToString(" — ")
    }

    override fun moveNotation(move: UiMove, seat: Seat): String =
        move.path.joinToString(" → ") { seat.userSquareName(it) }

    /** У шашек нет целевых зон уголков. */
    override fun legalTargetCells(session: GameSessionPort, side: Int): Set<Int> = emptySet()

    /** Пресетов расстановок нет — вариант выбирается в диалоге шашек. */
    override fun presetOptions(): List<RulesPresetOption> = emptyList()

    override fun defaultRulesId(): String = DraughtsVariants.DEFAULT
}
