package com.ugolki.assistant.games.corners

import com.ugolki.assistant.data.rulesForSavedGame
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.ParseResult
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.toUserNotation
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.voice.toSpeechText
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePlugin
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.RulesPresetOption
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.i18n.AppLanguage

/**
 * Плагин уголков: существующие правила, сессия и движок без изменений,
 * обёрнутые в общий интерфейс игр. Production: [CornersEngineAdapter]
 * вокруг UgolkiMoveEngine; тесты подставляют свой [EnginePort].
 */
class CornersPlugin(
    private val enginePort: EnginePort,
) : GamePlugin {

    override val id: GameId = GameId.CORNERS
    override val displayName: String = GameId.CORNERS.displayName()
    override val boardSize: Int = 8
    override val available: Boolean = true

    /** Язык реплик и сообщений; задаётся из GameViewModel. */
    private var language: AppLanguage = AppLanguage.RU

    override fun configureLanguage(language: AppLanguage) {
        this.language = language
    }

    override fun startSession(config: GameStartConfig): GameSessionPort {
        val rules = resolveRules(config.rulesId, config.startCells) ?: GameRules.STANDARD
        val initialBoard = config.startCells?.let { boardFromCells(it) } ?: rules.initialBoard()
        return CornersGameSessionAdapter(GameSession(rules = rules, seat = config.seat, initialBoard = initialBoard))
    }

    override suspend fun restoreSession(saved: SavedGameState?): GameSessionPort? {
        val saved = saved ?: return null
        if (saved.moves.isEmpty()) return null
        val startBoard = saved.startCells?.let { boardFromCells(it) }
        val rules = rulesForSavedGame(saved.rulesId, startBoard) ?: return null
        val session = if (startBoard != null) {
            GameSession(rules = rules, seat = saved.seat, initialBoard = startBoard)
        } else {
            GameSession(rules = rules, seat = saved.seat)
        }
        for ((from, to) in saved.moves) {
            if (session.apply(Move(from, to)) !is com.ugolki.assistant.game.ApplyResult.Applied) {
                return null
            }
        }
        return CornersGameSessionAdapter(session)
    }

    override fun engine(): EnginePort = enginePort

    override fun parseInput(text: String): MoveInput = when (val parsed = MoveParser.parse(text)) {
        is ParseResult.Success -> MoveInput.Simple(parsed.fromUser, parsed.toUser, parsed.promotion)
        is ParseResult.Failure -> MoveInput.Failure(parsed.error)
    }

    override fun parseErrorMessage(error: ParseError): String = when (error) {
        ParseError.EMPTY -> if (language == AppLanguage.EN) {
            "Enter a move, for example b2 b4"
        } else {
            "Введите ход, например b2 b4"
        }
        ParseError.WRONG_NUMBER_COUNT -> if (language == AppLanguage.EN) {
            "Two squares are needed: e.g. b2 b4 or 6 1 6 2"
        } else {
            "Нужны две клетки: например b2 b4 или 6 1 6 2"
        }
        ParseError.COORDINATE_OUT_OF_RANGE -> if (language == AppLanguage.EN) {
            "Rank and file are 1 to 8"
        } else {
            "Строка и столбец — от 1 до 8"
        }
        ParseError.UNKNOWN_TOKEN -> if (language == AppLanguage.EN) {
            "Could not understand the move. Example: b2 b4 or 6 1 6 2"
        } else {
            "Не понял ход. Пример: b2 b4 или 6 1 6 2"
        }
        ParseError.MIXED_FORMATS -> if (language == AppLanguage.EN) {
            "Two formats are mixed. Use b2 b4 or 6 1 6 2"
        } else {
            "Смешаны два формата. Используйте b2 b4 или 6 1 6 2"
        }
    }

    override fun moveNotation(move: UiMove, seat: Seat): String =
        Move(move.from, move.to).toUserNotation(seat)

    override fun moveSpeechText(move: UiMove, seat: Seat): String =
        Move(move.from, move.to).toSpeechText(seat, language)

    override fun legalTargetCells(session: GameSessionPort, side: Int): Set<Int> {
        val rules = (session as? CornersGameSessionAdapter)?.session?.rules ?: return emptySet()
        return rules.target(side).toSet()
    }

    override fun presetOptions(): List<RulesPresetOption> =
        RulesPresets.all(language).map { (label, rules) -> RulesPresetOption(label, rules) }

    override fun defaultRulesId(): String = GameRules.STANDARD.id

    /** Правила по ID пресета; custom — из стартовых клеток редактора. */
    private fun resolveRules(rulesId: String, startCells: List<Int>?): GameRules? {
        if (rulesId == GameRules.CUSTOM_ID) {
            val cells = startCells ?: return null
            return runCatching { GameRules.customFromBoard(boardFromCells(cells)) }.getOrNull()
        }
        return RulesPresets.all(language).firstOrNull { it.second.id == rulesId }?.second
            ?: if (rulesId == "standard") GameRules.STANDARD else null
    }
}
