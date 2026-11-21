package com.ugolki.assistant.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.manOf
import com.ugolki.assistant.game.ApplyResult
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.MoveEngine
import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.game.ParseError
import com.ugolki.assistant.game.ParseResult
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.UgolkiMoveEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
 * соперника пользователь вводит сам — тапом по доске или текстом.
 */
class GameViewModel(
    private val moveEngine: MoveEngine,
) : ViewModel() {

    constructor() : this(UgolkiMoveEngine())

    private var session = GameSession(seat = Seat.WHITE)
    private val _state = MutableStateFlow(snapshotState(session))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var positionVersion = 0

    init {
        startSearch()
    }

    fun onSquareTap(userSq: Int) {
        val current = _state.value
        if (current.status != ONGOING) {
            setMessage("Партия закончена")
            return
        }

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

    /**
     * Отменяет пару ходов: ход движка за пользователя и ход соперника,
     * на который тот ответил. Возвращает очередь сопернику, чтобы ошибочно
     * введённый ход можно было повторить.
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
            )
        }
        publish(clearSelection = true)
        startSearch()
    }

    fun onNewGame(seat: Seat) {
        cancelSearch()
        session = GameSession(seat = seat)
        _state.value = snapshotState(session)
        startSearch()
    }

    override fun onCleared() {
        cancelSearch()
        super.onCleared()
    }

    /** Запускает поиск, если очередь пользователя и партия ещё идёт. */
    private fun startSearch() {
        val current = _state.value
        if (current.status != ONGOING) return
        if (current.sideToMove != current.seat.engineSide) return
        if (current.isThinking) return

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
                moveEngine.search(board, side, ply)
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
                // Ходов нет — значит, партия уже закончилась; статус обновит publish.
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
                    publish(clearSelection = true)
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
        startSearch()
    }

    private fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        positionVersion++
        _state.update { it.copy(isThinking = false) }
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
    }

    private fun snapshotState(session: GameSession): GameUiState {
        val snapshot = session.snapshot()
        return GameUiState(
            cells = snapshot.cells,
            seat = snapshot.seat,
            sideToMove = snapshot.sideToMove,
            plyCount = snapshot.plyCount,
            status = snapshot.status,
            lastMove = snapshot.lastMove,
            canUndo = session.moves.isNotEmpty(),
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
}
