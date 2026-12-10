package com.ugolki.assistant.ui

import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.TOTAL_SQUARES
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameMenu
import com.ugolki.assistant.games.core.GameMenuItem
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.i18n.AppLanguage
import com.ugolki.assistant.i18n.AppStrings
import com.ugolki.assistant.update.PendingUpdate
import com.ugolki.assistant.voice.BlindInputState
import com.ugolki.assistant.voice.SpeechPhrases

enum class InputMode {
    VOICE,   // голосовой ввод (микрофон)
    BLIND,   // невидимый ввод (кнопка разделения экрана → полноэкранные тапы)
}

data class GameUiState(
    val cells: List<PieceView?> = List(TOTAL_SQUARES) { null },
    val seat: Seat = Seat.WHITE,
    val sideToMove: Int = WHITE,
    val plyCount: Int = 0,
    val status: Int = ONGOING,
    val lastMove: UiMove? = null,
    val selectedSq: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    /** Ход, который движок сделал за пользователя; его и надо повторить на доске. */
    val engineMove: UiMove? = null,
    /** Последний ход движка, хранится для команды "ещё раз" (повтор озвучки). */
    val lastEngineMove: UiMove? = null,
    val engineDepth: Int = 0,
    val isThinking: Boolean = false,
    val input: String = "",
    val message: String? = null,
    val canUndo: Boolean = false,
    /** Текущая игра — для заголовка и меню выбора. */
    val currentGame: GameId = GameId.CHESS,
    /** Пункты выпадающего меню выбора игры. */
    val games: List<GameMenuItem> = GameMenu.items(),
    /** Клеток в ряде у текущей игры (сейчас всегда 8; поле — задел на будущее). */
    val boardSize: Int = 8,
    /** Конфиг текущей партии, если она начата из редактора — для опции «как сейчас». */
    val editorStartConfig: GameStartConfig? = null,
    /** Режим ввода: голосовой или невидимый. */
    val inputMode: InputMode = InputMode.VOICE,
    /** Активен ли полноэкранный режим слепого ввода (две половины для тапов). */
    val isBlindMode: Boolean = false,
    /** Состояние автомата слепого ввода. */
    val blindState: BlindInputState = BlindInputState(),
    /** Пользовательская команда отмены хода. */
    val voiceCancelCommand: String = "нет стоп",
    /** Пользовательская команда повтора хода движка. */
    val voiceRepeatCommand: String = "ещё раз",
    /** Кнопка динамика: озвучивать в этой сессии. После перезахода выключена. */
    val ttsEnabled: Boolean = false,
    /** Разрешить озвучку динамиком телефона без наушников (настройка). */
    val speakWithoutHeadset: Boolean = false,
    /** Есть ли подключённая гарнитура. */
    val headsetConnected: Boolean = false,
    /** Непрерывный голосовой ввод включён: микрофон слушает сам, без кнопки. */
    val voiceEnabled: Boolean = false,
    /** Распознаватель сейчас слушает микрофон. */
    val isListening: Boolean = false,
    /** Партия восстанавливается из сохранения: показать загрузку, а не 3x3. */
    val isRestoring: Boolean = false,
    /** Скорость речи TTS (0.5f … 2.0f). */
    val ttsSpeechRate: Float = 1.0f,
    /** Громкость голоса TTS (0.0f … 1.0f). */
    val ttsVolume: Float = 0.7f,
    /**
     * Правила расстановки (дома и цели) — для подсветки целей на доске.
     * Только у уголков; у других игр null. Наследие уголков — уйдёт при
     * обобщении диалогов.
     */
    val cornersRules: GameRules? = GameRules.STANDARD,
    /** Голосовые реплики приложения. */
    val phrases: SpeechPhrases = SpeechPhrases(),
    /** Бюджет времени хода, секунд (для ползунка в настройках). */
    val timeBudgetSeconds: Float = 1.5f,
    /** Уровень сложности текущей игры (1..5); у уголков не используется. */
    val level: Int = 3,
    /** Активная разновидность шашек (для отображения и диалога «Новая игра»). */
    val draughtsVariant: String = "russian",
    /** Язык интерфейса и голоса. */
    val language: AppLanguage = AppLanguage.RU,
    /** Проверять новые релизы при запуске, если есть интернет. */
    val updateChecksEnabled: Boolean = true,
    /** Найдено обновление, когда уведомления запрещены: показать диалог. */
    val pendingUpdate: PendingUpdate? = null,
) {
    /** Строки текущего языка для сообщений и озвучки. */
    val strings: AppStrings get() = AppStrings(language)
    val isUserTurn: Boolean get() = sideToMove == seat.engineSide
    val isGameOver: Boolean get() = status != ONGOING
    val canEnterInput: Boolean get() = !isGameOver && !isThinking && !isUserTurn && !isBlindMode
    val canUseBlindInput: Boolean get() = !isGameOver && !isThinking && !isUserTurn && inputMode == InputMode.BLIND
}

/**
 * Переносит общие (не игровые) настройки из предыдущего состояния.
 *
 * Настройки одинаковы для всех игр и не должны сбрасываться при переключении
 * игры. Временное состояние партии (выбранная клетка, слепой ввод, ход,
 * сообщения) при этом не переносится — новая партия начинается с чистого
 * листа. Бюджет времени и уровень движка тоже не переносятся: они свои
 * у каждой игры.
 */
internal fun GameUiState.copyGeneralSettingsFrom(previous: GameUiState): GameUiState = copy(
    inputMode = previous.inputMode,
    speakWithoutHeadset = previous.speakWithoutHeadset,
    ttsSpeechRate = previous.ttsSpeechRate,
    ttsVolume = previous.ttsVolume,
    voiceCancelCommand = previous.voiceCancelCommand,
    voiceRepeatCommand = previous.voiceRepeatCommand,
    phrases = previous.phrases,
    ttsEnabled = previous.ttsEnabled,
    voiceEnabled = previous.voiceEnabled,
    // Язык — тоже общая настройка: смена игры не должна его сбрасывать.
    language = previous.language,
    updateChecksEnabled = previous.updateChecksEnabled,
    games = previous.games,
)
