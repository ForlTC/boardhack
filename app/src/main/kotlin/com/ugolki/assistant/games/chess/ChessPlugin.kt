package com.ugolki.assistant.games.chess

import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.ParseResult
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePlugin
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.RulesPresetOption
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.i18n.AppLanguage
import com.ugolki.assistant.voice.userSquareSpeech

/**
 * Плагин шахмат: правила — chesslib (Apache-2.0), поиск — Stockfish (UCI,
 * GPL-3.0). Уровень сложности управляет Skill Level движка.
 */
class ChessPlugin(
    private val stockfish: StockfishService,
) : GamePlugin {

    override val id: GameId = GameId.CHESS
    override val displayName: String = GameId.CHESS.displayName()
    override val boardSize: Int = 8
    override val available: Boolean = true

    /** Язык реплик и сообщений; задаётся из GameViewModel. */
    private var language: AppLanguage = AppLanguage.RU

    override fun configureLanguage(language: AppLanguage) {
        this.language = language
    }

    override fun startSession(config: GameStartConfig): GameSessionPort {
        val fen = config.startFen?.takeIf { it.isNotBlank() }
            ?: when (config.rulesId) {
                CHESS_STANDARD_RULES_ID, "" -> CHESS_START_FEN
                else -> config.rulesId // старый формат: FEN в rulesId
            }
        return ChessSession(seat = config.seat, startFen = fen)
    }

    override suspend fun restoreSession(saved: SavedGameState?): GameSessionPort? {
        val saved = saved ?: return null
        return ChessSession.restore(saved)
    }

    override fun engine(): EnginePort = stockfish

    override fun configureLevel(level: Int) {
        stockfish.setLevel(level)
    }

    /**
     * Текстовый ввод шахмат: та же координатная запись, что у уголков
     * (`e2 e4`, `е2 е4` кириллицей, `5 2 5 4` числами), плюс суффикс
     * превращения (`e7 e8 ферзь`, `e7e8q`).
     */
    override fun parseInput(text: String): MoveInput = when (val parsed = ChessTextParser.parse(text)) {
        is ParseResult.Success -> MoveInput.Simple(parsed.fromUser, parsed.toUser, parsed.promotion)
        is ParseResult.Failure -> MoveInput.Failure(parsed.error)
    }

    override fun parseErrorMessage(error: ParseError): String {
        val en = language == AppLanguage.EN
        return when (error) {
            ParseError.EMPTY -> if (en) "Enter a move, for example e2 e4" else "Введите ход, например e2 e4"
            ParseError.WRONG_NUMBER_COUNT -> if (en) {
                "Two squares are needed: e.g. e2 e4 or 5 2 5 4"
            } else {
                "Нужны две клетки: например e2 e4 или 5 2 5 4"
            }
            ParseError.COORDINATE_OUT_OF_RANGE -> if (en) "Rank and file are 1 to 8" else "Строка и столбец — от 1 до 8"
            ParseError.UNKNOWN_TOKEN -> if (en) {
                "Could not understand the move. Example: e2 e4 or knight g1 f3"
            } else {
                "Не понял ход. Пример: e2 e4 или конь г1 ф3"
            }
            ParseError.MIXED_FORMATS -> if (en) {
                "Two formats are mixed. Use e2 e4 or 5 2 5 4"
            } else {
                "Смешаны два формата. Используйте e2 e4 или 5 2 5 4"
            }
        }
    }

    override fun moveNotation(move: UiMove, seat: Seat): String =
        "${seat.userSquareName(move.from)} → ${seat.userSquareName(move.to)}"

    /**
     * Озвучка хода: «конь би один — фэ три»; рокировка — «рокировка
     * короткая»; превращение — «, превращение в ферзя». Пешка не
     * называется — её ход и так самый частый.
     */
    override fun moveSpeechText(move: UiMove, seat: Seat): String {
        val fromUser = seat.toUser(move.from)
        val toUser = seat.toUser(move.to)
        val en = language == AppLanguage.EN

        // Рокировка: король идёт на два файла по одной строке.
        if (move.pieceType == PieceType.KING &&
            move.from / 8 == move.to / 8 &&
            kotlin.math.abs(move.from % 8 - move.to % 8) == 2
        ) {
            val short = (move.to % 8) > (move.from % 8)
            if (en) return if (short) "castle kingside" else "castle queenside"
            return if (short) "рокировка короткая" else "рокировка длинная"
        }

        val pieceWord = move.pieceType
            ?.takeIf { it != PieceType.PAWN }
            ?.let { if (en) PIECE_SPEECH_EN[it] else PIECE_SPEECH[it] }
            ?.let { "$it " } ?: ""
        val squares = "${userSquareSpeech(fromUser, language)} — " +
            userSquareSpeech(toUser, language)
        val promotionSuffix = move.promotion?.let {
            if (en) ", promotion to ${PROMOTION_EN[it]}" else ", превращение в ${PROMOTION_ACCUSATIVE[it]}"
        } ?: ""
        return pieceWord + squares + promotionSuffix
    }

    /** Игры без целевых зон. */
    override fun legalTargetCells(session: GameSessionPort, side: Int): Set<Int> = emptySet()

    /** У шахмат нет пресетов расстановок — диалог новый игры свой. */
    override fun presetOptions(): List<RulesPresetOption> = emptyList()

    override fun defaultRulesId(): String = CHESS_STANDARD_RULES_ID

    private companion object {
        val PIECE_SPEECH = mapOf(
            PieceType.PAWN to "пешка",
            PieceType.KNIGHT to "конь",
            PieceType.BISHOP to "слон",
            PieceType.ROOK to "ладья",
            PieceType.QUEEN to "ферзь",
            PieceType.KING to "король",
        )

        val PIECE_SPEECH_EN = mapOf(
            PieceType.PAWN to "pawn",
            PieceType.KNIGHT to "knight",
            PieceType.BISHOP to "bishop",
            PieceType.ROOK to "rook",
            PieceType.QUEEN to "queen",
            PieceType.KING to "king",
        )

        /** Винительный падеж для «превращение в …». */
        val PROMOTION_ACCUSATIVE = mapOf(
            PieceType.QUEEN to "ферзя",
            PieceType.ROOK to "ладью",
            PieceType.BISHOP to "слона",
            PieceType.KNIGHT to "коня",
        )

        val PROMOTION_EN = mapOf(
            PieceType.QUEEN to "queen",
            PieceType.ROOK to "rook",
            PieceType.BISHOP to "bishop",
            PieceType.KNIGHT to "knight",
        )
    }
}

/**
 * Текстовый парсер шахматных ходов: координатная запись как в уголках
 * плюс необязательное слово превращения в конце. Легальность проверяет
 * сессия.
 */
object ChessTextParser {

    private val PROMOTION_WORDS = mapOf(
        "ферзь" to PieceType.QUEEN, "ферзем" to PieceType.QUEEN, "q" to PieceType.QUEEN,
        "ладья" to PieceType.ROOK, "ладью" to PieceType.ROOK, "r" to PieceType.ROOK,
        "слон" to PieceType.BISHOP, "слоном" to PieceType.BISHOP, "b" to PieceType.BISHOP,
        "конь" to PieceType.KNIGHT, "конем" to PieceType.KNIGHT, "n" to PieceType.KNIGHT,
        "queen" to PieceType.QUEEN, "rook" to PieceType.ROOK,
        "bishop" to PieceType.BISHOP, "knight" to PieceType.KNIGHT,
    )

    fun parse(text: String): ParseResult {
        val normalized = text.lowercase().replace('ё', 'е').trim()
        if (normalized.isBlank()) return ParseResult.Failure(ParseError.EMPTY)

        val tokens = normalized.split(Regex("[^a-zа-я\\d=]+")).filter { it.isNotBlank() }
        // Формы: "e2 e4", "e2e4", "e2-e4" (дефис уже в разделителях),
        // "e7e8q", "e7 e8 ферзь", "е2 е4" кириллицей, "5 2 5 4" числами.
        val squares = mutableListOf<Pair<Int, Int>>() // (file, rank) 0-based
        val digits = mutableListOf<Int>()
        var promotion: PieceType? = null

        for (token in tokens) {
            val compact = token.replace("=", "")
            when {
                // "e2e4" / "e7e8q": 4-5 знаков, обе половины — клетки.
                (compact.length == 4 || compact.length == 5) &&
                    isSquareText(compact.substring(0, 2)) &&
                    isSquareText(compact.substring(2, 4)) -> {
                    squares.add(squareIndex(compact.substring(0, 2))!!)
                    squares.add(squareIndex(compact.substring(2, 4))!!)
                    if (compact.length == 5) promotion = PROMOTION_WORDS[compact.substring(4)]
                }
                else -> {
                    val idx = squareIndex(compact)
                    if (idx != null) {
                        squares.add(idx)
                    } else if (compact.length == 1 && compact[0].isDigit()) {
                        digits.add(compact[0] - '0')
                    }
                    PROMOTION_WORDS[compact]?.let { promotion = it }
                }
            }
        }

        // Числовая форма отдельными словами: "5 2 5 4" → (столбец, строка) дважды.
        if (squares.isEmpty() && digits.size >= 4) {
            val c1 = digits[0]; val r1 = digits[1]
            val c2 = digits[2]; val r2 = digits[3]
            if (c1 in 1..8 && r1 in 1..8 && c2 in 1..8 && r2 in 1..8) {
                squares.add((c1 - 1) to (r1 - 1))
                squares.add((c2 - 1) to (r2 - 1))
            }
        }

        if (squares.size < 2) {
            return ParseResult.Failure(
                if (normalized.any { it.isDigit() }) ParseError.WRONG_NUMBER_COUNT else ParseError.UNKNOWN_TOKEN,
            )
        }
        val (fromFile, fromRank) = squares[0]
        val (toFile, toRank) = squares[1]
        return ParseResult.Success(
            fromUser = fromRank * 8 + fromFile,
            toUser = toRank * 8 + toFile,
            promotion = promotion,
        )
    }

    private fun isSquareText(text: String): Boolean = squareIndex(text) != null

    /** "e2" / "е2" (кириллица-близнец) → (file, rank); null — не клетка. */
    private fun squareIndex(text: String): Pair<Int, Int>? {
        if (text.length != 2) return null
        val file = fileIndex(text[0]) ?: return null
        val rank = text[1] - '1'
        if (rank !in 0..7) return null
        return file to rank
    }

    private fun fileIndex(c: Char): Int? = when (c) {
        'a', 'а' -> 0
        'b', 'б' -> 1
        'c', 'ц' -> 2
        'd', 'д' -> 3
        'e', 'е' -> 4
        'f', 'ф' -> 5
        'g', 'г' -> 6
        'h', 'и' -> 7
        else -> null
    }
}
