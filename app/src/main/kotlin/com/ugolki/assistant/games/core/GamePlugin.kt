package com.ugolki.assistant.games.core

import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.Seat

/** Параметры запуска новой партии. */
data class GameStartConfig(
    val seat: Seat,
    /**
     * Идентификатор правил/варианта. Уголки: "standard"/"3x4"/"4x4"/
     * "triangle" или [GameRules.CUSTOM_ID] (партия из редактора — тогда
     * задан [startCells]); шахматы: "standard"; шашки: "russian"/
     * "brazilian"/"english"/"standard"/"frisian"/"antidraughts"/"breakthrough"/"frysk".
     */
    val rulesId: String,
    /** Стартовые клетки (64 канонических значения фигур) — для редактора. */
    val startCells: List<Int>? = null,
    /** Стартовый FEN (шашки и другие игры, использующие FEN). */
    val startFen: String? = null,
)

/** Результат разбора текстового ввода хода. */
sealed interface MoveInput {

    /** Ход из двух пользовательских клеток; [promotion] — у шахмат. */
    data class Simple(
        val fromUser: Int,
        val toUser: Int,
        val promotion: PieceType? = null,
    ) : MoveInput

    /** Маршрут из 2+ пользовательских клеток (цепочки взятий шашек). */
    data class Route(val squares: List<Int>) : MoveInput

    /** Разбор не удался. */
    data class Failure(val error: ParseError) : MoveInput
}

/** Пункт меню выбора игры в заголовке. */
data class GameMenuItem(
    val id: GameId,
    val displayName: String,
    /** Игра ещё не реализована — пункт показывается, но недоступен. */
    val available: Boolean,
)

/**
 * Плагин игры: фасад между общим UI/ViewModel и правилами, движком,
 * парсером ввода и озвучкой конкретной игры.
 *
 * Часть членов — наследие уголков ([RulesPresetOption], [GameRules]);
 * диалоги новой игры и редактор уже игрово-независимы.
 */
interface GamePlugin {

    val id: GameId
    val displayName: String
    val boardSize: Int

    /** Все игры каталога доступны; флаг остаётся для будущих пунктов. */
    val available: Boolean

    fun startSession(config: GameStartConfig): GameSessionPort

    /** Восстановление из сохранения; null — если истории нет или она битая. */
    suspend fun restoreSession(saved: SavedGameState?): GameSessionPort?

    /** Поисковый движок этой игры. */
    fun engine(): EnginePort

    /** Разбор текстового ввода (`b2 b4`, `c3 e5 g7`); легальность — сессия. */
    fun parseInput(text: String): MoveInput

    /** Текстовое описание ошибки разбора для строки сообщения. */
    fun parseErrorMessage(error: ParseError): String

    /** Нотация хода в рамке пользователя (`b2 → b4`) — для строки статуса. */
    fun moveNotation(move: UiMove, seat: Seat): String

    /** Фраза хода для TTS («би два — ди четыре») — для озвучки. */
    fun moveSpeechText(move: UiMove, seat: Seat): String

    /**
     * Клетки-цели стороны для тонировки доски. Уголки — rules.target;
     * игры без целевых зон возвращают пустое множество.
     */
    fun legalTargetCells(session: GameSessionPort, side: Int): Set<Int>

    /** Пресеты расстановок для диалога новой игры (только уголки). */
    fun presetOptions(): List<RulesPresetOption>

    /** Пресет по умолчанию для новой партии без сохранения. */
    fun defaultRulesId(): String

    /** Уровень сложности игры; уголки управляют бюджетом времени иначе. */
    fun configureLevel(level: Int) {}

    /** Язык интерфейса и озвучки: реплики ходов и тексты ошибок. */
    fun configureLanguage(language: com.ugolki.assistant.i18n.AppLanguage) {}
}

/** Пресет расстановки — наследие уголков (диалог «Новая игра»). */
data class RulesPresetOption(
    val label: String,
    val rules: GameRules,
)
