package com.ugolki.assistant.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ugolki.assistant.data.GameRepository
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.UgolkiMoveEngine
import com.ugolki.assistant.games.chess.CHESS_STANDARD_RULES_ID
import com.ugolki.assistant.games.chess.ChessLevels
import com.ugolki.assistant.games.chess.ChessPlugin
import com.ugolki.assistant.games.chess.StockfishService
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameMenu
import com.ugolki.assistant.games.core.GamePlugin
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution
import com.ugolki.assistant.games.corners.CornersEngineAdapter
import com.ugolki.assistant.games.corners.CornersPlugin
import com.ugolki.assistant.games.draughts.DraughtsPlugin
import com.ugolki.assistant.games.draughts.DraughtsPythonBridge
import com.ugolki.assistant.voice.BlindInputState
import com.ugolki.assistant.voice.BlindPhase
import com.ugolki.assistant.voice.SpeechPhrases
import com.ugolki.assistant.voice.SpeechSynthesizer
import com.ugolki.assistant.voice.VoiceCommandExpander
import com.ugolki.assistant.voice.VoiceCommandMatcher
import com.ugolki.assistant.voice.VoiceRecognizer
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Ведёт физическую партию выбранной игры.
 *
 * За сторону пользователя играет движок: как только наступает его очередь,
 * поиск запускается сам, а найденный ход сразу применяется к позиции. Ходы
 * соперника пользователь вводит сам — тапом по доске, текстом, голосом или
 * в режиме слепого ввода.
 *
 * Игровая специфика (правила, движок, парсер, озвучка хода) спрятана за
 * [GamePlugin]; сам ViewModel знает только про общий интерфейс. Голосовой
 * ввод непрерывный: пока очередь соперника и микрофон разрешён,
 * распознаватель слушает сам и перезапускается после каждой фразы или
 * ошибки. Пока движок думает и пока TTS говорит — микрофон выключен
 * (полудуплекс).
 */
class GameViewModel(
    private val plugins: List<GamePlugin>,
    private val gameRepository: GameRepository? = null,
) : ViewModel() {

    /** Тестовый конструктор: одна игра (уголки) с подменным движком. */
    constructor(engine: EnginePort) : this(listOf(CornersPlugin(engine)), null)

    /** Тестовый конструктор с хранилищем. */
    constructor(engine: EnginePort, gameRepository: GameRepository) : this(
        listOf(CornersPlugin(engine)),
        gameRepository,
    )

    constructor(context: Context, engine: EnginePort) : this(engine, GameRepository(context))

    class Factory(private val context: Context) : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            val plugins = listOf(
                CornersPlugin(CornersEngineAdapter(UgolkiMoveEngine())),
                ChessPlugin(
                    StockfishService(
                        binaryPath = File(
                            context.applicationInfo.nativeLibraryDir,
                            "libstockfish.so",
                        ).absolutePath,
                    ),
                ),
                DraughtsPlugin(DraughtsPythonBridge()),
            )
            return GameViewModel(plugins, GameRepository(context)) as T
        }
    }

    private var plugin: GamePlugin = plugins.first()
    private var session: GameSessionPort = newDefaultSession()
    private val engine: EnginePort get() = plugin.engine()

    private val _state = MutableStateFlow(snapshotState(session))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    /** Бюджет времени поиска; берётся из настроек, по умолчанию 1500 мс. */
    private var timeBudgetMs: Long = 1500L

    private var searchJob: Job? = null
    private var positionVersion = 0

    // Очередь озвучки: фразы не обрывают друг друга, микрофон возвращается
    // только после последней. speakNow() прерывает очередь.
    private data class SpeechItem(val text: String, val onDone: (() -> Unit)? = null)
    private val speechQueue = ArrayDeque<SpeechItem>()
    private var isSpeaking = false
    private var speechGeneration = 0

    private var rateSaveJob: Job? = null
    private var volumeSaveJob: Job? = null
    private var cancelCommandSaveJob: Job? = null
    private var repeatCommandSaveJob: Job? = null

    // Голосовые зависимости (устанавливаются из MainActivity).
    var speechSynthesizer: SpeechSynthesizer? = null
    var voiceRecognizer: VoiceRecognizer? = null

    init {
        if (gameRepository == null) {
            startSearch()
        } else {
            // Партия восстанавливается из DataStore: пока идёт чтение, экран
            // показывает загрузку, а не стартовую позицию, поэтому бывшую
            // партию видно сразу.
            _state.update { it.copy(isRestoring = true) }
            viewModelScope.launch {
                val gameId = gameRepository.loadLastGame() ?: plugin.id
                // Читаем сохранение всегда: для уголков это ещё и миграция
                // старых ключей без префикса игры.
                selectGame(gameId, save = false)
                _state.value = snapshotState(session, _state.value)
                _state.update { it.copy(isRestoring = false) }
                startSearch()
            }
        }
    }

    /** Стартовая партия без сохранения: обычная рамка и пресет по умолчанию. */
    private fun newDefaultSession(): GameSessionPort =
        plugin.startSession(GameStartConfig(seat = Seat.WHITE, rulesId = plugin.defaultRulesId()))

    /**
     * Переключает игру: сохраняет текущую партию и восстанавливает (или
     * начинает) партию выбранной игры. Недоступные игры меню не предлагает.
     */
    fun switchGame(gameId: GameId) {
        val target = plugins.firstOrNull { it.id == gameId } ?: return
        if (!target.available || gameId == plugin.id) return
        viewModelScope.launch {
            selectGame(gameId, save = true)
            // В отличие от init, здесь партия может начинаться с хода
            // движка (белые в шахматах) — запускаем поиск сразу.
            if (_state.value.isUserTurn) startSearch() else ensureListening()
        }
    }

    private suspend fun selectGame(gameId: GameId, save: Boolean) {
        // Общие настройки переживают смену игры, временное состояние партии —
        // нет. Поэтому запоминаем предыдущее состояние до пересборки.
        val previous = _state.value
        stopListening()
        cancelSearch()
        speechQueue.clear()
        speechGeneration++
        isSpeaking = false
        if (save) {
            // Сохраняем партию, которую покидаем (до смены плагина).
            saveGameState()
        }
        plugin = plugins.firstOrNull { it.id == gameId } ?: plugins.first()
        val saved = gameRepository?.loadGameState(gameId)
        session = plugin.restoreSession(saved)
            ?: plugin.startSession(
                GameStartConfig(
                    seat = saved?.seat ?: Seat.WHITE,
                    rulesId = saved?.rulesId ?: plugin.defaultRulesId(),
                    startCells = saved?.startCells,
                    startFen = saved?.startFen,
                ),
            )
        val level = gameRepository?.loadGameLevel(gameId) ?: ChessLevels.DEFAULT_LEVEL
        timeBudgetMs = gameRepository?.loadGameTimeBudgetMs(gameId) ?: 1500L
        plugin.configureLevel(level)
        // Происхождение партии берём из сохранения: пункт «как сейчас (из
        // редактора)» зависит только от того, откуда взята текущая партия.
        editorStartConfig = saved?.takeIf { it.fromEditor }?.let { state ->
            GameStartConfig(
                seat = state.seat,
                rulesId = state.rulesId,
                startCells = state.startCells,
                startFen = state.startFen,
            )
        }
        _state.value = snapshotState(session)
            .copyGeneralSettingsFrom(previous)
            .copy(
                level = level,
                timeBudgetSeconds = timeBudgetMs / 1000f,
                editorStartConfig = editorStartConfig,
            )
        if (save) {
            gameRepository?.saveLastGame(gameId)
        }
    }

    /** Уровень сложности текущей игры (шахматы, шашки); сохраняется отдельно на игру. */
    fun setLevel(level: Int) {
        val clamped = level.coerceIn(1, 5)
        plugin.configureLevel(clamped)
        _state.update { it.copy(level = clamped) }
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveGameLevel(plugin.id, clamped) }
        }
    }

    /** Применяет бюджет времени из настроек и сохраняет для текущей игры. */
    fun setTimeBudgetMs(ms: Long) {
        timeBudgetMs = ms.coerceIn(100L, 60_000L)
        _state.update { it.copy(timeBudgetSeconds = timeBudgetMs / 1000f) }
        val gameId = plugin.id
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveGameTimeBudgetMs(gameId, timeBudgetMs) }
        }
    }

    /** Включает/выключает голосовой ввод. */
    fun setVoiceEnabled(enabled: Boolean) {
        _state.update { it.copy(voiceEnabled = enabled) }
        if (enabled) ensureListening() else stopListening()
    }

    /** Переключает голосовой ввод. */
    fun toggleVoiceInput() {
        setVoiceEnabled(!_state.value.voiceEnabled)
    }

    /** Переключает режим ввода: голосовой / невидимый. Микрофон выключается. */
    fun setInputMode(mode: InputMode) {
        _state.update { it.copy(inputMode = mode, isBlindMode = false) }
        stopListening()
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveInputMode(mode) }
        }
    }

    /** Задаёт скорость речи TTS. */
    fun setTtsSpeechRate(rate: Float) {
        _state.update { it.copy(ttsSpeechRate = rate) }
        speechSynthesizer?.speechRate = rate
        rateSaveJob?.cancel()
        rateSaveJob = viewModelScope.launch {
            delay(300)
            gameRepository?.saveTtsSpeechRate(rate)
        }
    }

    /** Задаёт громкость голоса TTS. */
    fun setTtsVolume(volume: Float) {
        _state.update { it.copy(ttsVolume = volume) }
        speechSynthesizer?.volume = volume
        volumeSaveJob?.cancel()
        volumeSaveJob = viewModelScope.launch {
            delay(300)
            gameRepository?.saveTtsVolume(volume)
        }
    }



    /** Пользовательская команда отмены хода. */
    fun setVoiceCancelCommand(command: String) {
        _state.update { it.copy(voiceCancelCommand = command) }
        cancelCommandSaveJob?.cancel()
        cancelCommandSaveJob = viewModelScope.launch {
            delay(400)
            gameRepository?.saveVoiceCancelCommand(command)
        }
    }

    /** Пользовательская команда повтора хода движка. */
    fun setVoiceRepeatCommand(command: String) {
        _state.update { it.copy(voiceRepeatCommand = command) }
        repeatCommandSaveJob?.cancel()
        repeatCommandSaveJob = viewModelScope.launch {
            delay(400)
            gameRepository?.saveVoiceRepeatCommand(command)
        }
    }

    private var phrasesSaveJob: Job? = null

    /** Изменяет реплики и сохраняет их (с задержкой, как команды). */
    fun setPhrases(phrases: SpeechPhrases) {
        _state.update { it.copy(phrases = phrases) }
        phrasesSaveJob?.cancel()
        phrasesSaveJob = viewModelScope.launch {
            delay(400)
            gameRepository?.saveVoicePhrases(phrases)
        }
    }

    /**
     * Применяет настройки, загруженные из DataStore, не записывая их
     * обратно. Вызывается один раз при старте экрана.
     *
     * Микрофон и кнопка динамика при перезаходе всегда выключены — их
     * включает пользователь. Восстанавливаются только «долгие» настройки.
     */
    fun applyLoadedSettings(
        inputMode: InputMode,
        speakWithoutHeadset: Boolean,
        ttsSpeechRate: Float,
        ttsVolume: Float,
        voiceCancelCommand: String,
        voiceRepeatCommand: String,
        phrases: SpeechPhrases,
    ) {
        speechSynthesizer?.speechRate = ttsSpeechRate
        speechSynthesizer?.volume = ttsVolume
        speechSynthesizer?.speakWithoutHeadset = speakWithoutHeadset
        _state.update {
            it.copy(
                inputMode = inputMode,
                speakWithoutHeadset = speakWithoutHeadset,
                ttsSpeechRate = ttsSpeechRate,
                ttsVolume = ttsVolume,
                voiceCancelCommand = voiceCancelCommand,
                voiceRepeatCommand = voiceRepeatCommand,
                phrases = phrases,
            )
        }
    }

    /**
     * Кнопка динамика: включает озвучку в этой сессии. Без гарнитуры и без
     * настройки «озвучивать без наушников» кнопка не включается — показываем
     * подсказку. Выключать можно всегда.
     */
    fun toggleTts() {
        val current = _state.value
        if (!current.ttsEnabled && !canSpeakWhenEnabled()) {
            setMessage("Подключите наушники")
            return
        }
        setTtsEnabled(!current.ttsEnabled)
    }

    /** Звук возможен, если есть гарнитура или разрешён динамик без наушников. */
    private fun canSpeakWhenEnabled(): Boolean =
        _state.value.speakWithoutHeadset || speechSynthesizer?.isHeadsetConnected == true

    /** Кнопка динамика — настройка сессии, в DataStore не пишется. */
    fun setTtsEnabled(enabled: Boolean) {
        _state.update { it.copy(ttsEnabled = enabled) }
    }

    /** Настройка «озвучивать ходы движка без наушников» — сохраняется. */
    fun setSpeakWithoutHeadset(enabled: Boolean) {
        _state.update { it.copy(speakWithoutHeadset = enabled) }
        speechSynthesizer?.speakWithoutHeadset = enabled
        if (!enabled && speechSynthesizer?.isHeadsetConnected != true) {
            // Без гарнитуры говорить некому — гасим кнопку динамика.
            _state.update { it.copy(ttsEnabled = false) }
        }
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveSpeakWithoutHeadset(enabled) }
        }
    }

    fun onInputChange(text: String) {
        _state.update { it.copy(input = text, message = null) }
    }

    fun onSubmitInput() {
        if (_state.value.status != ONGOING) {
            setMessage("Партия закончена")
            return
        }

        when (val parsed = plugin.parseInput(_state.value.input)) {
            is MoveInput.Simple ->
                handleUserMoveResult(session.resolveUserMove(parsed.fromUser, parsed.toUser))
            is MoveInput.Route ->
                handleUserMoveResult(session.resolveRoute(parsed.squares))
            is MoveInput.Failure ->
                setMessage(plugin.parseErrorMessage(parsed.error))
        }
    }

    private fun handleUserMoveResult(result: SessionApplyResult) {
        when (result) {
            is SessionApplyResult.Applied -> afterManualMove()
            SessionApplyResult.Illegal -> {
                setMessage("Так ходить нельзя")
                speakMoveImpossible()
            }
            SessionApplyResult.NotYourPiece -> {
                setMessage(notYourPieceMessage())
                speakToHeadset(notYourPieceMessage())
            }
            SessionApplyResult.GameOver -> setMessage("Партия закончена")
        }
    }

    // ── Озвучка ─────────────────────────────────────────────────

    /** Ставит фразу в очередь: она заговорит после текущей. */
    private fun enqueueSpeech(text: String, onDone: (() -> Unit)? = null) {
        if (!canSpeak()) {
            onDone?.invoke()
            return
        }
        speechQueue.addLast(SpeechItem(text, onDone))
        pumpSpeech()
    }

    /** Прерывает очередь и говорит фразу сразу. */
    private fun speakNow(text: String, onDone: (() -> Unit)? = null) {
        if (!canSpeak()) {
            onDone?.invoke()
            return
        }
        val synth = speechSynthesizer ?: run {
            onDone?.invoke()
            return
        }
        speechGeneration++
        val generation = speechGeneration
        speechQueue.clear()
        isSpeaking = true
        synth.speak(text) {
            if (generation != speechGeneration) return@speak
            isSpeaking = false
            if (speechQueue.isEmpty()) onDone?.invoke()
            pumpSpeech()
        }
    }

    /** Запускает следующую фразу очереди, если сейчас ничего не говорится. */
    private fun pumpSpeech() {
        if (isSpeaking) return
        val synth = speechSynthesizer
        if (synth == null) {
            isSpeaking = false
            return
        }
        val item = speechQueue.removeFirstOrNull() ?: return
        isSpeaking = true
        val generation = speechGeneration
        synth.speak(item.text) {
            if (generation != speechGeneration) return@speak
            isSpeaking = false
            if (speechQueue.isEmpty()) item.onDone?.invoke()
            pumpSpeech()
        }
    }

    private fun canSpeak(): Boolean {
        val current = _state.value
        if (!current.ttsEnabled) return false
        // В наушники — всегда; динамик телефона только с разрешающей настройкой.
        return current.speakWithoutHeadset || speechSynthesizer?.isHeadsetConnected == true
    }

    /** Озвучивает ход движка. Сохраняет ход для команды "ещё раз". */
    private fun speakEngineMove(move: UiMove?, onDone: () -> Unit) {
        if (move == null) {
            onDone()
            return
        }
        val current = _state.value
        // Сохраняем последний ход движка для команды "ещё раз".
        _state.update { it.copy(lastEngineMove = move) }

        if (!canSpeak()) {
            onDone()
            return
        }
        // enqueue, а не speakNow: после «Ход … применён» фраза движка
        // должна звучать следующей, а не обрывать её.
        enqueueSpeech(plugin.moveSpeechText(move, current.seat), onDone)
        // В слепом режиме после хода движка снова спрашиваем «откуда».
        if (_state.value.isBlindMode) enqueueSpeech(_state.value.phrases.askFrom)
    }

    /** Повторно озвучивает последний ход движка (команда "ещё раз"). */
    fun repeatLastEngineMove() {
        val move = _state.value.lastEngineMove
        if (move == null) {
            speakNow(_state.value.phrases.noMoveToRepeat)
            return
        }
        if (!canSpeak()) return
        speakNow(plugin.moveSpeechText(move, _state.value.seat))
    }

    /** Говорит фразу в гарнитуру, если можно. */
    private fun speakToHeadset(text: String) {
        enqueueSpeech(text)
    }

    /** Сообщает голосом, что ход невозможен. */
    private fun speakMoveImpossible() {
        speakNow("Этот ход невозможен.")
    }

    // ── Вспомогательное ─────────────────────────────────────────

    /** Запускает поиск, если очередь пользователя и партия ещё идёт. */
    private fun startSearch() {
        val current = _state.value
        if (current.status != ONGOING) return
        if (current.sideToMove != current.seat.engineSide) return
        if (current.isThinking) return

        stopListening()
        cancelSearch()
        val version = ++positionVersion
        val position = session.positionSnapshot()
        val side = session.sideToMove
        val ply = session.plyCount

        _state.update {
            it.copy(
                isThinking = true,
                engineMove = null,
                engineDepth = 0,
                selectedSq = null,
                legalTargets = emptySet(),
                message = null,
            )
        }

        searchJob = viewModelScope.launch {
            val result = try {
                engine.search(position, side, ply, timeBudgetMs)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (version != positionVersion) return@launch

            if (result == null) {
                _state.update { it.copy(isThinking = false, message = "Не удалось найти ход") }
                return@launch
            }

            val move = result.move
            if (move == null) {
                _state.update { it.copy(isThinking = false) }
                publish(clearSelection = true)
                return@launch
            }

            // На низких уровнях шахмат иногда выбираем случайный ход вместо
            // лучшего, чтобы разница между уровнями была реально заметна.
            val finalMove = if (plugin is ChessPlugin && Random.nextDouble() < ChessLevels.randomMoveChanceFor(_state.value.level)) {
                session.legalMoves().randomOrNull() ?: move
            } else {
                move
            }

            when (session.apply(finalMove)) {
                is SessionApplyResult.Applied -> {
                    positionVersion++
                    _state.update {
                        it.copy(
                            isThinking = false,
                            input = "",
                            message = null,
                            engineMove = session.lastMove,
                            lastEngineMove = session.lastMove,
                            engineDepth = result.depth,
                        )
                    }
                    saveGameState()
                    publish(clearSelection = true)
                    // Озвучиваем ответ и только затем возвращаем микрофон.
                    speakEngineMove(finalMove) { ensureListening() }
                    // Страховка: если по какой-то причине TTS-колбэк не вызовет
                    // ensureListening, вернём микрофон после короткой паузы.
                    viewModelScope.launch restartAfterSpeech@ {
                        delay(800)
                        if (_state.value.isThinking) return@restartAfterSpeech
                        ensureListening()
                    }
                }
                else -> {
                    _state.update {
                        it.copy(
                            isThinking = false,
                            message = "Не удалось применить ход движка",
                        )
                    }
                }
            }
        }
    }

    /**
     * Отменяет пару ходов: ход движка за пользователя и ход соперника,
     * на который тот ответил. Возвращает очередь сопернику.
     */
    fun onUndo() {
        if (session.moves.isEmpty()) return
        cancelSearch()
        session.undo()
        while (session.moves.isNotEmpty() && session.sideToMove == session.seat.engineSide) {
            session.undo()
        }
        _state.update {
            it.copy(
                input = "",
                selectedSq = null,
                legalTargets = emptySet(),
                message = null,
                engineMove = null,
                engineDepth = 0,
                blindState = newBlindState(),
                lastEngineMove = lastEngineMoveInSession(),
            )
        }
        publish(clearSelection = true)
        saveGameState()
        if (_state.value.isUserTurn) startSearch() else ensureListening()
    }

    fun onNewGame(seat: Seat, rules: GameRules? = null) {
        startNewGameWithRules(rules ?: session.cornersRules ?: GameRules.STANDARD, seat)
    }

    /** Новая партия текущей игры; [rulesId] — вариант (шашки) или null. */
    fun onNewGameForCurrentGame(seat: Seat, rulesId: String? = null, startFen: String? = null) {
        // Партия из редактора несёт FEN; стандартная партия — нет. По этому
        // признаку и решается, показывать ли пункт «как сейчас (из редактора)».
        restartSession(
            GameStartConfig(
                seat = seat,
                rulesId = rulesId ?: plugin.defaultRulesId(),
                startFen = startFen,
            ),
            fromEditor = startFen != null,
        )
    }

    fun startNewGameWithRules(newRules: GameRules, seat: Seat) {
        // Произвольные правила уголков бывают только из редактора.
        val fromEditor = newRules.id == GameRules.CUSTOM_ID
        restartSession(
            GameStartConfig(
                seat = seat,
                rulesId = newRules.id,
                startCells = if (fromEditor) {
                    session.saveState().startCells
                } else {
                    null
                },
            ),
            fromEditor = fromEditor,
        )
    }

    fun startNewGameWithBoard(board: Board, seat: Seat, newRules: GameRules = GameRules.STANDARD) {
        restartSession(
            GameStartConfig(
                seat = seat,
                rulesId = newRules.id,
                startCells = board.snapshot().toList(),
            ),
            fromEditor = newRules.id == GameRules.CUSTOM_ID,
        )
    }

    /** Новая партия в шахматы с произвольным FEN из редактора. */
    fun startNewGameWithChessFen(fen: String, seat: Seat) {
        restartSession(
            GameStartConfig(
                seat = seat,
                rulesId = CHESS_STANDARD_RULES_ID,
                startFen = fen,
            ),
            fromEditor = true,
        )
    }

    /** Новая партия в шашки с выбранной разновидностью и FEN из редактора. */
    fun startNewGameWithDraughtsFen(variant: String, fen: String, seat: Seat) {
        restartSession(
            GameStartConfig(
                seat = seat,
                rulesId = variant,
                startFen = fen,
            ),
            fromEditor = true,
        )
    }

    /** Новая партия в игре gameId с конфигом из редактора — переключает плагин. */
    fun startEditorGame(gameId: GameId, config: GameStartConfig) {
        val target = plugins.firstOrNull { it.id == gameId } ?: return
        plugin = target
        viewModelScope.launch {
            val level = gameRepository?.loadGameLevel(gameId) ?: ChessLevels.DEFAULT_LEVEL
            timeBudgetMs = gameRepository?.loadGameTimeBudgetMs(gameId) ?: 1500L
            plugin.configureLevel(level)
            restartSession(config, fromEditor = true)
            _state.update { it.copy(level = level, timeBudgetSeconds = timeBudgetMs / 1000f) }
            gameRepository?.let { repo ->
                viewModelScope.launch {
                    repo.saveLastGame(gameId)
                    saveGameState()
                }
            }
        }
    }

    /** Сохраняет серийный черновик редактора для игры gameId. */
    fun saveEditorDraft(gameId: GameId, data: String) {
        // Кэш обновляем сразу: черновик не должен пропасть, даже если запись
        // в DataStore ещё не завершилась.
        editorDrafts[gameId] = data
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveEditorDraft(gameId, data) }
        }
    }

    /** Загружает серийный черновик редактора для игры gameId (кэш, затем DataStore). */
    suspend fun loadEditorDraft(gameId: GameId): String? {
        editorDrafts[gameId]?.let { return it }
        val data = gameRepository?.loadEditorDraft(gameId) ?: return null
        editorDrafts[gameId] = data
        return data
    }

    private val editorDrafts = mutableStateMapOf<GameId, String>()

    /**
     * Конфиг текущей партии, если она начата из редактора (для опции
     * «как сейчас» в диалоге новой игры). Хранится рядом с партией и
     * восстанавливается из сохранения.
     */
    private var editorStartConfig: GameStartConfig? = null

    private fun restartSession(config: GameStartConfig, fromEditor: Boolean = false) {
        stopListening()
        cancelSearch()
        speechQueue.clear()
        speechGeneration++
        isSpeaking = false
        session = plugin.startSession(config)
        editorStartConfig = if (fromEditor) config else null
        _state.value = snapshotState(session, _state.value).copy(
            // Новая партия — временное состояние (слепой ввод) сбрасывается.
            isBlindMode = false,
            blindState = newBlindState(),
            editorStartConfig = editorStartConfig,
        )
        saveGameState()
        startSearch()
    }

    /**
     * Сбрасывает все настройки к значениям по умолчанию и сохраняет их.
     * Партию и её историю не трогает.
     */
    fun resetSettingsToDefaults() {
        val defaults = SpeechPhrases()
        speechSynthesizer?.speechRate = 1.0f
        speechSynthesizer?.volume = 0.7f
        speechSynthesizer?.speakWithoutHeadset = false
        _state.update {
            it.copy(
                inputMode = InputMode.VOICE,
                speakWithoutHeadset = false,
                ttsSpeechRate = 1.0f,
                ttsVolume = 0.7f,
                voiceCancelCommand = "нет стоп",
                voiceRepeatCommand = "ещё раз",
                phrases = defaults,
                timeBudgetSeconds = 1.5f,
                ttsEnabled = false,
            )
        }
        timeBudgetMs = 1500L
        stopListening()
        val gameId = plugin.id
        gameRepository?.let { repo ->
            viewModelScope.launch {
                repo.saveInputMode(InputMode.VOICE)
                repo.saveSpeakWithoutHeadset(false)
                repo.saveTtsSpeechRate(1.0f)
                repo.saveTtsVolume(0.7f)
                repo.saveVoiceCancelCommand("нет стоп")
                repo.saveVoiceRepeatCommand("ещё раз")
                repo.saveVoicePhrases(defaults)
                repo.saveGameTimeBudgetMs(gameId, 1500L)
                repo.saveGameLevel(gameId, ChessLevels.DEFAULT_LEVEL)
            }
        }
        plugin.configureLevel(ChessLevels.DEFAULT_LEVEL)
        _state.update { it.copy(level = ChessLevels.DEFAULT_LEVEL) }
    }

    override fun onCleared() {
        cancelSearch()
        speechQueue.clear()
        speechGeneration++
        voiceRecognizer?.cancel()
        plugins.forEach { it.engine().shutdown() }
        speechSynthesizer?.shutdown()
        super.onCleared()
    }

    /** Обработка тапа по доске: выбор шашки или ход. */
    fun onSquareTap(userSq: Int) {
        val current = _state.value
        if (current.status != ONGOING || current.isBlindMode || current.isThinking) return

        val engineSq = current.seat.toEngine(userSq)
        val selected = current.selectedSq
        if (selected != null && engineSq in current.legalTargets) {
            applyEngineMove(selected, engineSq)
            return
        }
        if (selected == engineSq) {
            _state.update { it.copy(selectedSq = null, legalTargets = emptySet()) }
            return
        }

        val piece = current.cells.getOrElse(engineSq) { null }
        if (piece?.side == current.sideToMove) {
            val targets = session.legalMoves()
                .asSequence()
                .filter { it.from == engineSq }
                .map { it.to }
                .toSet()
            _state.update {
                it.copy(selectedSq = engineSq, legalTargets = targets, message = null)
            }
        } else {
            _state.update { it.copy(selectedSq = null, legalTargets = emptySet()) }
        }
    }

    private fun applyEngineMove(from: Int, to: Int) {
        when (session.resolveUserMove(session.seat.toUser(from), session.seat.toUser(to))) {
            is SessionApplyResult.Applied -> afterManualMove()
            SessionApplyResult.Illegal -> {
                setMessage("Так ходить нельзя")
                speakMoveImpossible()
            }
            SessionApplyResult.NotYourPiece -> {
                setMessage(notYourPieceMessage())
                speakToHeadset(notYourPieceMessage())
            }
            SessionApplyResult.GameOver -> setMessage("Партия закончена")
        }
    }

    private fun afterManualMove() {
        cancelSearch()
        _state.update {
            it.copy(
                input = "",
                selectedSq = null,
                legalTargets = emptySet(),
                message = null,
                engineMove = null,
                engineDepth = 0,
            )
        }
        publish(clearSelection = true)
        saveGameState()
        startSearch()
    }

    private fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        positionVersion++
        _state.update { it.copy(isThinking = false) }
    }

    /** Сохраняет текущее состояние партии в DataStore. */
    private fun saveGameState() {
        val repo = gameRepository ?: return
        val gameId = plugin.id
        // Происхождение партии сохраняем рядом с ней: пункт «как сейчас
        // (из редактора)» должен пережить перезапуск приложения.
        val saved = session.saveState().copy(fromEditor = editorStartConfig != null)
        viewModelScope.launch { repo.saveGameState(gameId, saved) }
    }

    private fun publish(clearSelection: Boolean = false) {
        _state.update { old ->
            old.copy(
                cells = session.cells,
                seat = session.seat,
                boardSize = session.boardSize,
                sideToMove = session.sideToMove,
                plyCount = session.plyCount,
                status = session.status,
                lastMove = session.lastMove,
                canUndo = session.moves.isNotEmpty(),
                draughtsVariant = (session as? com.ugolki.assistant.games.draughts.DraughtsSession)?.variant
                    ?: old.draughtsVariant,
                selectedSq = if (clearSelection) null else old.selectedSq,
                legalTargets = if (clearSelection) emptySet() else old.legalTargets,
            )
        }
        if (session.status != ONGOING) stopListening()
    }

    private fun snapshotState(session: GameSessionPort, current: GameUiState? = null): GameUiState {
        return GameUiState(
            cells = session.cells,
            seat = session.seat,
            sideToMove = session.sideToMove,
            plyCount = session.plyCount,
            status = session.status,
            lastMove = session.lastMove,
            canUndo = session.moves.isNotEmpty(),
            currentGame = plugin.id,
            games = GameMenu.items(),
            boardSize = session.boardSize,
            blindState = current?.blindState ?: BlindInputState(),
            isBlindMode = current?.isBlindMode ?: false,
            voiceCancelCommand = current?.voiceCancelCommand ?: "нет стоп",
            voiceRepeatCommand = current?.voiceRepeatCommand ?: "ещё раз",
            inputMode = current?.inputMode ?: InputMode.VOICE,
            ttsEnabled = current?.ttsEnabled ?: false,
            speakWithoutHeadset = current?.speakWithoutHeadset ?: false,
            ttsSpeechRate = current?.ttsSpeechRate ?: 1.0f,
            ttsVolume = current?.ttsVolume ?: 0.7f,
            headsetConnected = speechSynthesizer?.isHeadsetConnected == true,
            voiceEnabled = current?.voiceEnabled ?: false,
            isListening = false,
            isRestoring = current?.isRestoring ?: false,
            lastEngineMove = current?.lastEngineMove,
            cornersRules = session.cornersRules,
            phrases = current?.phrases ?: SpeechPhrases(),
            editorStartConfig = current?.editorStartConfig,
            timeBudgetSeconds = timeBudgetMs / 1000f,
            level = current?.level ?: ChessLevels.DEFAULT_LEVEL,
            draughtsVariant = (session as? com.ugolki.assistant.games.draughts.DraughtsSession)?.variant
                ?: com.ugolki.assistant.games.draughts.DraughtsVariants.DEFAULT,
        )
    }

    private fun setMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    private fun notYourPieceMessage(): String =
        if (session.isUserTurn) "Сейчас ваш ход — выберите свою шашку"
        else "Сейчас ход соперника — введите его шашку"

    // ── Голосовой ввод (непрерывный) ─────────────────────────────

    /** Запускает прослушивание, если сейчас уместно слушать (очередь соперника). */
    fun ensureListening() {
        val current = _state.value
        val recognizer = voiceRecognizer ?: return
        if (!current.voiceEnabled) return
        // Микрофон работает только в голосовом режиме ввода и вне слепого экрана.
        if (current.inputMode != InputMode.VOICE) return
        if (current.isListening) return
        if (current.isBlindMode || current.isThinking || current.isUserTurn) return
        if (current.status != ONGOING) return
        if (!recognizer.isAvailable) return
        recognizer.startListening()
        _state.update { it.copy(isListening = true) }
    }

    private fun stopListening() {
        voiceRecognizer?.stopListening()
        if (_state.value.isListening) {
            _state.update { it.copy(isListening = false) }
        }
    }

    fun onVoiceResults(results: List<String>) {
        val current = _state.value
        _state.update { it.copy(isListening = false) }
        if (current.status != ONGOING || current.isUserTurn || current.isBlindMode) return

        // Пользовательские команды проверяются раньше разбора хода.
        if (VoiceCommandMatcher.matches(results, current.voiceCancelCommand)) {
            cancelMoveByVoiceCommand()
            restartListeningShortly()
            return
        }
        if (VoiceCommandMatcher.matches(results, current.voiceRepeatCommand)) {
            repeatLastEngineMove()
            restartListeningShortly()
            return
        }

        // Пользовательские команды букв и цифр подставляются до разбора
        // фразы: одинаково работает для уголков, шахмат и шашек.
        val expanded = VoiceCommandExpander.expand(results, current.phrases)
        when (val candidate = session.resolveVoiceInput(expanded)) {
            is VoiceMoveResolution.Applied -> {
                when (session.apply(candidate.move)) {
                    is SessionApplyResult.Applied -> {
                        // Дальше думает движок; микрофон вернётся после его
                        // ответа и озвучки (полудуплекс).
                        afterManualMove()
                        return
                    }
                    SessionApplyResult.Illegal -> {
                        setMessage("Так ходить нельзя")
                        speakMoveImpossible()
                    }
                    SessionApplyResult.NotYourPiece -> {
                        setMessage(notYourPieceMessage())
                        speakToHeadset(notYourPieceMessage())
                    }
                    SessionApplyResult.GameOver -> setMessage("Партия закончена")
                }
            }
            is VoiceMoveResolution.Ambiguous ->
                setMessage("Несколько ходов подходят — уточните")
            // Координат не услышали — молчим и слушаем дальше.
            is VoiceMoveResolution.NotUnderstood -> Unit
        }
        // Фраза не подошла — слушаем дальше.
        restartListeningShortly()
    }

    fun onVoiceError(error: Int) {
        _state.update { it.copy(isListening = false) }
        if (error == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            // Микрофон запрещён — больше не дёргаем распознаватель.
            _state.update { it.copy(voiceEnabled = false, message = "Микрофон запрещён") }
            return
        }
        // Мимолётные ошибки распознавателя (нет речи, таймаут, сеть, коды 5/8)
        // не показываем: они частые и бесполезные — просто слушаем дальше.
        if (error == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY) return
        restartListeningShortly()
    }

    /** Распознаватель останавливается после каждой фразы — перезапускаем. */
    private fun restartListeningShortly() {
        viewModelScope.launch {
            delay(400)
            ensureListening()
        }
    }

    // ── Слепой ввод (полноэкранный, тапами) ──────────────────────

    fun toggleBlindMode() {
        val current = _state.value
        if (current.status != ONGOING) return
        // Не отменяем поиск движка: панель можно открыть, пока он думает.
        val entering = !current.isBlindMode
        _state.update {
            it.copy(
                isBlindMode = entering,
                blindState = if (entering) newBlindState() else current.blindState,
                selectedSq = null,
                legalTargets = emptySet(),
                input = "",
                message = null,
            )
        }
        if (entering) {
            stopListening()
            // Пока движок думает за пользователя, вводить нечего.
            if (!current.isUserTurn) speakNow(current.phrases.askFrom)
        } else if (current.inputMode == InputMode.VOICE) {
            ensureListening()
        }
    }

    fun onBlindTap(isLeft: Boolean) {
        val current = _state.value
        if (!current.canUseBlindInput) return

        val before = current.blindState
        val updated = before.tap(isLeft)
        if (updated == before) {
            // Пустую группу нельзя перепрыгнуть чужой половиной.
            speechSynthesizer?.vibrateShort()
            return
        }
        _state.update { it.copy(blindState = updated, message = updated.error) }

        if (updated.error != null) {
            // Сброс группы (больше восьми тапов) — двойной сигнал.
            speechSynthesizer?.vibrateDouble()
        } else {
            // Короткий сигнал на каждый принятый тап по букве/цифре.
            speechSynthesizer?.vibrateShort()
        }

        if (updated.phase == BlindPhase.ERROR) {
            // Автомат заморожен в ERROR: сбрасываем ввод, сообщение остаётся
            // на экране, ввод сразу активен.
            _state.update { it.copy(blindState = newBlindState()) }
            return
        }

        // Переход «откуда» → «куда»: слово, потом первая буква тапа.
        if (before.phase == BlindPhase.FROM_ROW && updated.phase == BlindPhase.TO_COL) {
            speakNow("Куда")
        }
        // Буква/цифра этого тапа прерывает предыдущую озвучку, чтобы не
        // отставать от экрана.
        tapName(updated)?.let { name ->
            if (updated.phase == BlindPhase.TO_COL && before.phase == BlindPhase.FROM_ROW) {
                enqueueSpeech(name)
            } else {
                speakNow(name)
            }
        }

        when (updated.phase) {
            BlindPhase.COMMITTED -> applyBlindMove(updated.committedMove!!)
            else -> Unit
        }
    }

    /**
     * Подтверждение цифры (вызывается из UI-кнопки «Подтвердить»):
     * фиксирует текущую цифру и переходит к следующей группе.
     */
    fun confirmBlindInput(): Boolean {
        val current = _state.value
        if (!current.isBlindMode) return false
        if (current.blindState.phase == BlindPhase.COMMITTED) return true
        // Подтверждаем цифру: тапаем по противоположной половине, чтобы
        // сохранить текущую цифру и перейти к следующей группе.
        val bs = current.blindState
        val updated = bs.tap(isLeft = !bs.expectsLeft)
        if (updated != bs) {
            _state.update { it.copy(blindState = updated) }
            when (updated.phase) {
                BlindPhase.COMMITTED -> applyBlindMove(updated.committedMove!!)
                else -> Unit
            }
        }
        return true
    }

    /**
     * Отмена (долгое зажатие левой половины или кнопка «Отменить»):
     * отменяет незавершённый ввод, иначе откатывает последний ход
     * соперника (вместе с ответом движка).
     */
    fun cancelMove(): Boolean {
        val current = _state.value
        if (current.isBlindMode) {
            val bs = current.blindState
            val hasInput = bs.currentDigit > 0 || bs.fromCol != null ||
                bs.fromRow != null || bs.toCol != null || bs.toRow != null
            if (hasInput) {
                _state.update { it.copy(blindState = newBlindState(), message = null) }
                speakNow(current.phrases.inputInterrupted)
                speechSynthesizer?.vibrateDouble()
                return true
            }
            cancelLastOpponentMove(speakIfNothing = false)
            return true
        }
        return cancelLastOpponentMove(speakIfNothing = false)
    }

    /** Голосовая команда отмены: то же, что долгое зажатие левой половины. */
    fun cancelMoveByVoiceCommand() {
        cancelLastOpponentMove(speakIfNothing = true)
    }

    private fun applyBlindMove(move: Pair<Int, Int>) {
        when (session.resolveUserMove(move.first, move.second)) {
            is SessionApplyResult.Applied -> {
                speechSynthesizer?.vibrateShort()
                val text = moveSpeech(move)
                _state.update {
                    it.copy(
                        blindState = newBlindState(),
                        input = "",
                        message = null,
                        selectedSq = null,
                        legalTargets = emptySet(),
                    )
                }
                speakNow(appliedPhrase(text))
                afterManualMove()
            }
            SessionApplyResult.Illegal -> blindError(_state.value.phrases.moveImpossible)
            SessionApplyResult.NotYourPiece -> blindError(_state.value.phrases.moveImpossible)
            SessionApplyResult.GameOver -> blindError(_state.value.phrases.gameOver)
        }
    }

    private fun appliedPhrase(move: String): String =
        _state.value.phrases.moveApplied.replace(SpeechPhrases.MOVE_TOKEN, move)

    private fun cancelledPhrase(move: String): String =
        _state.value.phrases.moveCancelled.replace(SpeechPhrases.MOVE_TOKEN, move)

    /** Ход в пользовательских клетках → фраза «би три — би четыре». */
    private fun moveSpeech(move: Pair<Int, Int>): String {
        val seat = _state.value.seat
        val engineMove = UiMove(seat.toEngine(move.first), seat.toEngine(move.second))
        return plugin.moveSpeechText(engineMove, seat)
    }

    private fun newBlindState(): BlindInputState = BlindInputState()

    private fun tapName(state: BlindInputState): String? {
        val digit = state.currentDigit
        if (digit !in 1..session.boardSize) return null
        return when (state.phase) {
            BlindPhase.FROM_COL, BlindPhase.TO_COL -> SquareFileNames[digit - 1]
            BlindPhase.FROM_ROW, BlindPhase.TO_ROW -> SquareRankNames[digit - 1]
            else -> null
        }
    }

    private fun moverAt(index: Int): Int {
        val sideAfter = session.sideToMove
        val opposite = if (sideAfter == WHITE) BLACK else WHITE
        return if ((session.plyCount - index) % 2 == 1) opposite else sideAfter
    }

    /**
     * Откатывает последний ход соперника и все ответы движка после него.
     * Возвращает true, если что-то откатили.
     */
    private fun cancelLastOpponentMove(speakIfNothing: Boolean): Boolean {
        val current = _state.value
        if (current.status != ONGOING) return false
        val moves = session.moves
        val opponentSide = if (session.seat.engineSide == WHITE) BLACK else WHITE
        val index = moves.indices.lastOrNull { i ->
            moverAt(i) == opponentSide
        } ?: -1
        if (index < 0) {
            if (speakIfNothing) speakNow(current.phrases.nothingToCancel)
            return false
        }
        val cancelled = moves[index]
        stopListening()
        cancelSearch()
        while (session.moves.size > index) session.undo()
        _state.update {
            it.copy(
                input = "",
                selectedSq = null,
                legalTargets = emptySet(),
                message = null,
                engineMove = null,
                engineDepth = 0,
                blindState = newBlindState(),
                lastEngineMove = lastEngineMoveInSession(),
            )
        }
        publish(clearSelection = true)
        saveGameState()
        val text = plugin.moveSpeechText(cancelled, session.seat)
        speakNow(cancelledPhrase(text)) {
            if (!_state.value.isBlindMode) ensureListening()
        }
        speechSynthesizer?.vibrateDouble()
        return true
    }

    /** Последний ход движка в текущей истории — для команды «ещё раз». */
    private fun lastEngineMoveInSession(): UiMove? {
        val engineSide = session.seat.engineSide
        val index = session.moves.indices.lastOrNull { i ->
            moverAt(i) == engineSide
        } ?: -1
        return if (index >= 0) session.moves[index] else null
    }

    /** Ошибка слепого ввода: сброс ввода, двойная вибрация и голос. */
    private fun blindError(text: String) {
        // Ввод возвращается в исходное состояние, как при применённом ходе:
        // сообщение остаётся на экране, тапы сразу работают.
        _state.update { it.copy(blindState = newBlindState(), message = text) }
        speakNow(text)
        speechSynthesizer?.vibrateDouble()
    }

    private val SquareFileNames = listOf("эй", "би", "си", "ди", "и", "эф", "джи", "аш", "ай", "джей")
    private val SquareRankNames = listOf("один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять", "десять")

}
