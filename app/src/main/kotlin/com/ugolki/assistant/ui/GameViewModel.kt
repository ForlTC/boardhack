package com.ugolki.assistant.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ugolki.assistant.data.GameRepository
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.manOf
import com.ugolki.assistant.game.ApplyResult
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.MoveCandidate
import com.ugolki.assistant.game.MoveCandidate.Ambiguous
import com.ugolki.assistant.game.MoveCandidate.Applied
import com.ugolki.assistant.game.MoveCandidate.NotUnderstood
import com.ugolki.assistant.game.MoveCandidates
import com.ugolki.assistant.game.MoveEngine
import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.ParseResult
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.UgolkiMoveEngine
import com.ugolki.assistant.voice.BlindInputState
import com.ugolki.assistant.voice.BlindPhase
import com.ugolki.assistant.voice.SpeechSynthesizer
import com.ugolki.assistant.voice.VoiceRecognizer
import com.ugolki.assistant.voice.toSpeechText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Ведёт физическую партию.
 *
 * За сторону пользователя играет движок: как только наступает его очередь,
 * поиск запускается сам, а найденный ход сразу применяется к позиции. Ходы
 * соперника пользователь вводит сам — тапом по доске, текстом, голосом или
 * в режиме слепого ввода.
 *
 * Голосовой ввод непрерывный: пока очередь соперника и микрофон разрешён,
 * распознаватель слушает сам и перезапускается после каждой фразы или
 * ошибки. Пока движок думает и пока TTS говорит — микрофон выключен
 * (полудуплекс).
 */
class GameViewModel(
    private val moveEngine: MoveEngine,
    private val gameRepository: GameRepository? = null,
) : ViewModel() {

    constructor(context: Context, moveEngine: MoveEngine) : this(moveEngine, GameRepository(context))

    class Factory(
        private val context: Context,
        private val moveEngine: MoveEngine = UgolkiMoveEngine(),
    ) : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return GameViewModel(context, moveEngine) as T
        }
    }

    private var rules: GameRules = GameRules.STANDARD
    private var session = GameSession(rules = rules, seat = Seat.WHITE)
    private val _state = MutableStateFlow(snapshotState(session))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    /** Бюджет времени поиска; берётся из настроек, по умолчанию 1500 мс. */
    private var timeBudgetMs: Long = 1500L

    private var searchJob: Job? = null
    private var positionVersion = 0
    private var boardDisplayJob: Job? = null
    private var blindCommitJob: Job? = null

    // Голосовые зависимости (устанавливаются из MainActivity).
    var speechSynthesizer: SpeechSynthesizer? = null
    var voiceRecognizer: VoiceRecognizer? = null

    init {
        // Восстановление сохранённой партии — один раз при создании,
        // не из композиции: повторный вызов затирал бы выделение шашки.
        gameRepository?.let { repo ->
            viewModelScope.launch {
                val saved = repo.loadGameState()
                if (saved != null) {
                    session = saved
                    rules = saved.rules
                    timeBudgetMs = repo.loadTimeBudgetMs()
                    _state.value = snapshotState(session, _state.value)
                    startSearch()
                }
            }
        }
        startSearch()
    }

    /** Применяет бюджет времени из настроек. */
    fun setTimeBudgetMs(ms: Long) {
        timeBudgetMs = ms.coerceIn(100L, 60_000L)
    }

    fun onSquareTap(userSq: Int) {
        val current = _state.value
        if (current.status != ONGOING || current.isBlindMode) return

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

        val man = current.cells.getOrElse(engineSq) { EMPTY }
        if (man == manOf(current.sideToMove)) {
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

    fun onInputChange(text: String) {
        _state.update { it.copy(input = text, message = null) }
    }

    fun onSubmitInput() {
        if (_state.value.status != ONGOING) {
            setMessage("Партия закончена")
            return
        }

        when (val parsed = MoveParser.parse(_state.value.input)) {
            is ParseResult.Success -> {
                when (session.resolveUserMove(parsed.fromUser, parsed.toUser)) {
                    is ApplyResult.Applied -> afterManualMove()
                    ApplyResult.Illegal -> setMessage("Так ходить нельзя")
                    ApplyResult.NotYourPiece -> setMessage(notYourPieceMessage())
                    ApplyResult.GameOver -> setMessage("Партия закончена")
                }
            }
            is ParseResult.Failure -> setMessage(parseErrorMessage(parsed.error))
        }
    }

    // ── Слепой ввод ──────────────────────────────────────────────

    fun toggleBlindMode() {
        val current = _state.value
        if (current.status != ONGOING) return
        cancelSearch()
        boardDisplayJob?.cancel()
        boardDisplayJob = null
        blindCommitJob?.cancel()
        blindCommitJob = null
        val entering = !current.isBlindMode
        _state.update {
            it.copy(
                isBlindMode = entering,
                blindState = if (entering) BlindInputState() else current.blindState,
                showBoardOnly = false,
                selectedSq = null,
                legalTargets = emptySet(),
                input = "",
                message = null,
            )
        }
        if (entering) stopListening() else ensureListening()
    }

    fun onBlindTap(isLeft: Boolean) {
        val current = _state.value
        if (!current.isBlindMode || current.status != ONGOING) return
        blindCommitJob?.cancel()
        blindCommitJob = null

        val now = System.currentTimeMillis()
        val updated = current.blindState.tap(isLeft, now)
        _state.update { it.copy(blindState = updated, message = updated.error) }

        val haptics = speechSynthesizer
        when {
            updated.phase == BlindPhase.ERROR -> haptics?.vibrateDouble()
            updated.digitsSaved > current.blindState.digitsSaved -> {
                // Цифра принята; после второй (откуда готов) — заметный сигнал.
                if (updated.digitsSaved == 2) haptics?.vibrateLong() else haptics?.vibrateShort()
            }
            updated.error != null -> haptics?.vibrateDouble()
            else -> Unit
        }

        if (updated.phase == BlindPhase.COMMITTED) {
            applyBlindMove(updated.committedMove!!)
        } else if (updated.phase == BlindPhase.TO_COL && updated.currentDigit > 0) {
            // Авто-коммит после тишины: таймер в ViewModel.
            blindCommitJob = viewModelScope.launch {
                delay(BlindCommitSilenceMs)
                val latest = _state.value.blindState
                if (latest.phase == BlindPhase.TO_COL && latest.currentDigit > 0) {
                    val committed = latest.commit(System.currentTimeMillis())
                    _state.update { it.copy(blindState = committed) }
                    if (committed.phase == BlindPhase.COMMITTED) {
                        applyBlindMove(committed.committedMove!!)
                    }
                }
            }
        }
    }

    fun onBlindCommit() {
        val current = _state.value
        if (!current.isBlindMode) return
        blindCommitJob?.cancel()
        blindCommitJob = null

        val now = System.currentTimeMillis()
        val updated = current.blindState.commit(now)
        _state.update { it.copy(blindState = updated, message = updated.error) }
        if (updated.phase == BlindPhase.COMMITTED) {
            applyBlindMove(updated.committedMove!!)
        } else {
            speechSynthesizer?.vibrateDouble()
        }
    }

    fun onBlindClearHalf(isLeft: Boolean) {
        val current = _state.value
        if (!current.isBlindMode) return
        blindCommitJob?.cancel()
        blindCommitJob = null
        val updated = current.blindState.clearHalf(isLeft)
        _state.update { it.copy(blindState = updated, message = null) }
        speechSynthesizer?.vibrateShort()
    }

    fun onBlindReset() {
        val current = _state.value
        if (!current.isBlindMode) return
        blindCommitJob?.cancel()
        blindCommitJob = null
        _state.update { it.copy(blindState = BlindInputState(), message = null) }
        speechSynthesizer?.vibrateShort()
    }

    private fun applyBlindMove(move: Pair<Int, Int>) {
        when (session.resolveUserMove(move.first, move.second)) {
            is ApplyResult.Applied -> {
                speechSynthesizer?.vibrateLong()
                _state.update {
                    it.copy(
                        blindState = BlindInputState(),
                        input = "",
                        message = null,
                        selectedSq = null,
                        legalTargets = emptySet(),
                    )
                }
                afterManualMove()
            }
            ApplyResult.Illegal -> blindError("Так ходить нельзя")
            ApplyResult.NotYourPiece -> blindError(notYourPieceMessage())
            ApplyResult.GameOver -> blindError("Партия закончена")
        }
    }

    /** Ошибка слепого ввода: двойная вибрация и голос в наушник. */
    private fun blindError(text: String) {
        speechSynthesizer?.vibrateDouble()
        _state.update { it.copy(message = text) }
        speakToHeadset(text)
    }

    // ── Голосовой ввод (непрерывный) ─────────────────────────────

    /** Общий выключатель микрофона; выключено по умолчанию только без разрешения. */
    fun toggleVoiceInput() {
        val enabled = !_state.value.voiceEnabled
        _state.update { it.copy(voiceEnabled = enabled, message = null) }
        if (enabled) ensureListening() else stopListening()
    }

    fun setVoiceEnabled(enabled: Boolean) {
        _state.update { it.copy(voiceEnabled = enabled) }
        if (enabled) ensureListening() else stopListening()
    }

    /** Запускает прослушивание, если сейчас уместно слушать (очередь соперника). */
    fun ensureListening() {
        val current = _state.value
        val recognizer = voiceRecognizer ?: return
        if (!current.voiceEnabled) return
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

        val candidate = MoveCandidates.candidatesFor(session, results)
        when (candidate) {
            is Applied -> {
                when (session.apply(candidate.move)) {
                    is ApplyResult.Applied -> {
                        // Дальше думает движок; микрофон вернётся после его
                        // ответа и озвучки (полудуплекс).
                        afterManualMove()
                        return
                    }
                    ApplyResult.Illegal -> setMessage("Так ходить нельзя")
                    ApplyResult.NotYourPiece -> setMessage(notYourPieceMessage())
                    ApplyResult.GameOver -> setMessage("Партия закончена")
                }
            }
            is Ambiguous -> setMessage("Несколько ходов подходят — уточните")
            is NotUnderstood -> setMessage("Не понял ход. Повторите.")
        }
        // Фраза не подошла — слушаем дальше.
        restartListeningShortly()
    }

    fun onVoiceError(error: Int) {
        _state.update { it.copy(isListening = false, message = voiceErrorMessage(error)) }
        if (error == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            // Микрофон запрещён — больше не дёргаем распознаватель.
            _state.update { it.copy(voiceEnabled = false) }
            return
        }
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

    // ── TTS ──────────────────────────────────────────────────────

    fun toggleTts() {
        val enabled = !_state.value.ttsEnabled
        _state.update { it.copy(ttsEnabled = enabled) }
        gameRepository?.let { repo ->
            viewModelScope.launch { repo.saveTtsEnabled(enabled) }
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        _state.update { it.copy(ttsEnabled = enabled) }
    }

    /**
     * Озвучивает ход движка в гарнитуру; [onDone] вызывается, когда фраза
     * договорена (или озвучки не было) — по нему возвращается микрофон.
     */
    private fun speakEngineMove(move: Move?, onDone: () -> Unit) {
        if (move == null) {
            onDone()
            return
        }
        val current = _state.value
        if (!current.ttsEnabled) {
            onDone()
            return
        }
        val synthesizer = speechSynthesizer
        if (synthesizer == null) {
            onDone()
            return
        }
        if (!synthesizer.isHeadsetConnected) {
            synthesizer.vibrateShort()
            onDone()
            return
        }
        synthesizer.speak(move.toSpeechText(current.seat)) { onDone() }
    }

    /** Говорит фразу в гарнитуру, если можно; без гарнитуры — только вибрация. */
    private fun speakToHeadset(text: String) {
        val synthesizer = speechSynthesizer ?: return
        if (!synthesizer.isHeadsetConnected) return
        synthesizer.speak(text) {}
    }

    // ── Вспомогательное ─────────────────────────────────────────

    /** Запускает поиск, если очередь пользователя и партия ещё идёт. */
    private fun startSearch() {
        val current = _state.value
        if (current.status != ONGOING) return
        if (current.sideToMove != current.seat.engineSide) return
        if (current.isThinking) return
        if (current.isBlindMode && current.showBoardOnly) return

        stopListening()
        cancelSearch()
        val version = ++positionVersion
        val board = session.boardCopy()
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
                moveEngine.search(board, side, ply, timeBudgetMs)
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

            when (session.apply(move)) {
                is ApplyResult.Applied -> {
                    positionVersion++
                    _state.update {
                        it.copy(
                            isThinking = false,
                            input = "",
                            message = null,
                            engineMove = session.lastMove,
                            engineDepth = result.depth,
                        )
                    }
                    saveGameState()
                    // Если в режиме слепого ввода — показываем доску 3 сек.
                    if (_state.value.isBlindMode) {
                        boardDisplayJob?.cancel()
                        boardDisplayJob = viewModelScope.launch {
                            _state.update { it.copy(showBoardOnly = true) }
                            delay(3000)
                            if (version == positionVersion) {
                                _state.update { it.copy(showBoardOnly = false) }
                            }
                        }
                    }
                    publish(clearSelection = true)
                    // Озвучиваем ответ и только затем возвращаем микрофон.
                    // Если TTS не говорит (выключено / нет гарнитуры), onDone
                    // срабатывает сразу — микрофон включается без задержки.
                    speakEngineMove(move) { ensureListening() }
                    // Страховка: если по какой-то причине TTS-колбэк не вызовет
                    // ensureListening, вернём микрофон после короткой паузы.
                    viewModelScope.launch {
                        delay(800)
                        if (_state.value.isThinking) return@launch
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
        boardDisplayJob?.cancel()
        boardDisplayJob = null
        blindCommitJob?.cancel()
        blindCommitJob = null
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
                blindState = BlindInputState(),
                showBoardOnly = false,
            )
        }
        publish(clearSelection = true)
        saveGameState()
        if (_state.value.isUserTurn) startSearch() else ensureListening()
    }

    fun onNewGame(seat: Seat) {
        startNewGameWithRules(rules, seat)
    }

    fun startNewGameWithRules(newRules: GameRules, seat: Seat) {
        rules = newRules
        restartSession { GameSession(rules = newRules, seat = seat) }
    }

    fun startNewGameWithBoard(board: Board, seat: Seat, newRules: GameRules = GameRules.STANDARD) {
        rules = newRules
        restartSession { GameSession(rules = newRules, seat = seat, initialBoard = board) }
    }

    private fun restartSession(newSession: () -> GameSession) {
        stopListening()
        cancelSearch()
        boardDisplayJob?.cancel()
        boardDisplayJob = null
        blindCommitJob?.cancel()
        blindCommitJob = null
        session = newSession()
        _state.value = snapshotState(session, _state.value)
        saveGameState()
        startSearch()
    }

    override fun onCleared() {
        cancelSearch()
        boardDisplayJob?.cancel()
        boardDisplayJob = null
        blindCommitJob?.cancel()
        blindCommitJob = null
        voiceRecognizer?.cancel()
        speechSynthesizer?.shutdown()
        super.onCleared()
    }

    private fun applyEngineMove(from: Int, to: Int) {
        when (session.resolveUserMove(session.seat.toUser(from), session.seat.toUser(to))) {
            is ApplyResult.Applied -> afterManualMove()
            ApplyResult.Illegal -> setMessage("Так ходить нельзя")
            ApplyResult.NotYourPiece -> setMessage(notYourPieceMessage())
            ApplyResult.GameOver -> setMessage("Партия закончена")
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
        gameRepository?.let { repo ->
            viewModelScope.launch {
                repo.saveGameState(session)
            }
        }
    }

    private fun publish(clearSelection: Boolean = false) {
        val snapshot = session.snapshot()
        _state.update { old ->
            old.copy(
                cells = snapshot.cells,
                seat = snapshot.seat,
                sideToMove = snapshot.sideToMove,
                plyCount = snapshot.plyCount,
                status = snapshot.status,
                lastMove = snapshot.lastMove,
                canUndo = session.moves.isNotEmpty(),
                selectedSq = if (clearSelection) null else old.selectedSq,
                legalTargets = if (clearSelection) emptySet() else old.legalTargets,
            )
        }
        if (snapshot.status != ONGOING) stopListening()
    }

    private fun snapshotState(session: GameSession, current: GameUiState? = null): GameUiState {
        val snapshot = session.snapshot()
        return GameUiState(
            cells = snapshot.cells,
            seat = snapshot.seat,
            sideToMove = snapshot.sideToMove,
            plyCount = snapshot.plyCount,
            status = snapshot.status,
            lastMove = snapshot.lastMove,
            canUndo = session.moves.isNotEmpty(),
            blindState = current?.blindState ?: BlindInputState(),
            isBlindMode = current?.isBlindMode ?: false,
            ttsEnabled = current?.ttsEnabled ?: true,
            headsetConnected = speechSynthesizer?.isHeadsetConnected == true,
            voiceEnabled = current?.voiceEnabled ?: true,
            isListening = false,
            rules = session.rules,
        )
    }

    private fun setMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    private fun notYourPieceMessage(): String =
        if (session.isUserTurn) "Сейчас ваш ход — выберите свою шашку"
        else "Сейчас ход соперника — введите его шашку"

    private fun parseErrorMessage(error: ParseError): String = when (error) {
        ParseError.EMPTY -> "Введите ход, например b2 b4"
        ParseError.WRONG_NUMBER_COUNT -> "Нужны две клетки: например b2 b4 или 6 1 6 2"
        ParseError.COORDINATE_OUT_OF_RANGE -> "Строка и столбец — от 1 до 8"
        ParseError.UNKNOWN_TOKEN -> "Не понял ход. Пример: b2 b4 или 6 1 6 2"
        ParseError.MIXED_FORMATS -> "Смешаны два формата. Используйте b2 b4 или 6 1 6 2"
    }

    private fun voiceErrorMessage(error: Int): String = when (error) {
        android.speech.SpeechRecognizer.ERROR_NO_MATCH -> "Не удалось распознать"
        android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Время вышло, повторите"
        android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Распознаватель занят"
        android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет разрешения на микрофон"
        else -> "Ошибка распознавания"
    }

    private companion object {
        const val BlindCommitSilenceMs = 1200L
    }
}
