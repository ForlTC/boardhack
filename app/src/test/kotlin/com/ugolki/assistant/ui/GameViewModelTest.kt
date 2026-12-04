package com.ugolki.assistant.ui

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.EngineSearchResult
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.corners.toUiMove
import com.ugolki.assistant.voice.SpeechPhrases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTest {

    /** Возвращает первый легальный ход — предсказуемая имитация движка. */
    private class FirstLegalMoveEngine : EnginePort {
        var calls = 0
            private set

        /** Правила, с которыми прошёл последний поиск. */
        var lastRules: GameRules? = null
            private set

        override suspend fun search(
            position: GamePosition,
            sideToMove: Int,
            plyCount: Int,
            timeBudgetMs: Long,
        ): EngineSearchResult {
            calls++
            val corners = position as GamePosition.Corners
            lastRules = corners.rules
            val move = MoveGenerator.generateLegalMoves(corners.board, sideToMove).firstOrNull()
            return EngineSearchResult(move = move?.toUiMove(), depth = 5)
        }
    }

    /** Движок, который не находит ход: позиция остаётся за пользователем. */
    private class NoMoveEngine : EnginePort {
        override suspend fun search(
            position: GamePosition,
            sideToMove: Int,
            plyCount: Int,
            timeBudgetMs: Long,
        ): EngineSearchResult = EngineSearchResult(move = null, depth = 0)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun initialStateMove(): Move =
        MoveGenerator.generateLegalMoves(Board.initial(), WHITE).first()

    @Test
    fun testSetLevelClampsAndUpdatesState() {
        val viewModel = GameViewModel(NoMoveEngine())

        viewModel.setLevel(0)
        assertEquals(1, viewModel.state.value.level)

        viewModel.setLevel(99)
        assertEquals(5, viewModel.state.value.level)
    }

    @Test
    fun testEnginePlaysUserSideImmediately() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())

        val state = viewModel.state.value
        val expected = initialStateMove()
        assertEquals(1, state.plyCount)
        assertEquals(BLACK, state.sideToMove)
        assertEquals(expected.from, state.lastMove?.from)
        assertEquals(expected.to, state.lastMove?.to)
        assertEquals(expected.from, state.engineMove?.from)
        assertEquals(expected.to, state.engineMove?.to)
        assertEquals(5, state.engineDepth)
        assertFalse(state.isThinking)
        assertTrue(state.canUndo)
    }

    @Test
    fun testEngineDoesNotPlayOpponentSide() {
        val engine = FirstLegalMoveEngine()
        val viewModel = GameViewModel(engine)
        val callsAfterStart = engine.calls

        viewModel.onNewGame(Seat.BLACK)

        val state = viewModel.state.value
        assertEquals(Seat.BLACK, state.seat)
        assertEquals(WHITE, state.sideToMove)
        assertEquals(0, state.plyCount)
        assertFalse(state.isUserTurn)
        assertNull(state.engineMove)
        // Движок не должен был искаться для чужой стороны.
        assertEquals(callsAfterStart, engine.calls)
    }

    @Test
    fun testOpponentMoveTriggersEngineReply() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        assertEquals(1, viewModel.state.value.plyCount)

        val reference = GameSession(seat = Seat.WHITE)
        reference.apply(initialStateMove())
        val opponentMove = reference.legalMoves().first()
        val input = "${Seat.WHITE.userSquareName(opponentMove.from)} " +
            Seat.WHITE.userSquareName(opponentMove.to)

        viewModel.onInputChange(input)
        viewModel.onSubmitInput()

        val state = viewModel.state.value
        assertEquals(3, state.plyCount)
        assertEquals(BLACK, state.sideToMove)
        assertFalse(state.isThinking)
        assertNotNull(state.engineMove)
        assertEquals(state.lastMove, state.engineMove)
        assertEquals("", state.input)
    }

    @Test
    fun testCompactNumericOpponentMoveApplies() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())

        val reference = GameSession(seat = Seat.WHITE)
        reference.apply(initialStateMove())
        val opponentMove = reference.legalMoves().first()
        val input = "${Seat.WHITE.userRow(opponentMove.from)}" +
            "${Seat.WHITE.userCol(opponentMove.from)} " +
            "${Seat.WHITE.userRow(opponentMove.to)}" +
            Seat.WHITE.userCol(opponentMove.to)

        viewModel.onInputChange(input)
        viewModel.onSubmitInput()

        assertEquals(3, viewModel.state.value.plyCount)
        assertEquals(BLACK, viewModel.state.value.sideToMove)
    }

    @Test
    fun testIllegalMoveShowsMessage() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onInputChange("a1 a2")
        viewModel.onSubmitInput()

        val state = viewModel.state.value
        assertEquals(0, state.plyCount)
        assertEquals(WHITE, state.sideToMove)
        assertEquals("Так ходить нельзя", state.message)
    }

    @Test
    fun testWrongSideShowsMessage() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onInputChange("f6 f5")
        viewModel.onSubmitInput()

        assertEquals(0, viewModel.state.value.plyCount)
        assertEquals(
            "Сейчас ваш ход — выберите свою шашку",
            viewModel.state.value.message,
        )
    }

    @Test
    fun testParserErrorShowsRangeMessage() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onInputChange("9 1 9 2")
        viewModel.onSubmitInput()

        assertEquals("Строка и столбец — от 1 до 8", viewModel.state.value.message)
    }

    @Test
    fun testUndoRemovesEngineAndOpponentMoves() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        val engineMove = initialStateMove()

        val reference = GameSession(seat = Seat.WHITE)
        reference.apply(engineMove)
        val opponentMove = reference.legalMoves().first()
        viewModel.onInputChange(
            "${Seat.WHITE.userSquareName(opponentMove.from)} " +
                Seat.WHITE.userSquareName(opponentMove.to),
        )
        viewModel.onSubmitInput()
        assertEquals(3, viewModel.state.value.plyCount)

        viewModel.onUndo()

        val state = viewModel.state.value
        assertEquals(1, state.plyCount)
        assertEquals(BLACK, state.sideToMove)
        assertEquals(engineMove.from, state.lastMove?.from)
        assertEquals(engineMove.to, state.lastMove?.to)
        assertNull(state.engineMove)
        assertTrue(state.canUndo)
        assertFalse(state.isThinking)
    }

    @Test
    fun testUndoAtStartDoesNothingVisible() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        // Доска снова в начальной позиции, движок сразу предлагает ход.
        viewModel.onUndo()

        val state = viewModel.state.value
        assertEquals(1, state.plyCount)
        assertEquals(BLACK, state.sideToMove)
        assertNotNull(state.engineMove)
    }

    @Test
    fun testOpponentMoveClearsPreviousEngineMove() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        assertNotNull(viewModel.state.value.engineMove)

        val reference = GameSession(seat = Seat.WHITE)
        reference.apply(initialStateMove())
        val opponentMove = reference.legalMoves().first()
        viewModel.onInputChange(
            "${Seat.WHITE.userSquareName(opponentMove.from)} " +
                Seat.WHITE.userSquareName(opponentMove.to),
        )
        viewModel.onSubmitInput()

        // Движок ответил, но предыдущий (уже сыгранный) ход не должен висеть.
        assertEquals(viewModel.state.value.lastMove, viewModel.state.value.engineMove)
        assertEquals(5, viewModel.state.value.engineDepth)
    }

    @Test
    fun testNewGameAsBlackStartsWithOpponentTurn() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onNewGame(Seat.BLACK)

        val state = viewModel.state.value
        assertEquals(Seat.BLACK, state.seat)
        assertEquals(WHITE, state.sideToMove)
        assertFalse(state.isUserTurn)
        assertEquals(0, state.plyCount)
    }

    @Test
    fun testTapSelectsPieceAndTargetsAreLegal() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onSquareTap(9) // b2

        val state = viewModel.state.value
        assertEquals(9, state.selectedSq)
        assertTrue(state.legalTargets.isNotEmpty())
        assertTrue(11 in state.legalTargets) // d2 — прыжок через c2
    }

    @Test
    fun testTapMovesSelectedPiece() {
        val viewModel = GameViewModel(NoMoveEngine())
        viewModel.onSquareTap(9)
        viewModel.onSquareTap(11)

        val state = viewModel.state.value
        assertEquals(1, state.plyCount)
        assertNull(state.selectedSq)
        assertEquals(9, state.lastMove?.from)
        assertEquals(11, state.lastMove?.to)
    }

    @Test
    fun testEnginePlaysBlackSeatAfterOpponentMove() {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        viewModel.onNewGame(Seat.BLACK)

        val whiteMove = MoveGenerator.generateLegalMoves(Board.initial(), WHITE).first()
        viewModel.onInputChange(
            "${Seat.BLACK.userSquareName(whiteMove.from)} " +
                Seat.BLACK.userSquareName(whiteMove.to),
        )
        viewModel.onSubmitInput()

        val state = viewModel.state.value
        assertEquals(Seat.BLACK, state.seat)
        assertEquals(2, state.plyCount)
        assertEquals(WHITE, state.sideToMove)
        assertNotNull(state.engineMove)
        assertFalse(state.isThinking)
    }

    @Test
    fun testInputIsDisabledWhileEngineThinksOrOnUserTurn() {
        val state = GameUiState(
            sideToMove = WHITE,
            seat = Seat.WHITE,
            isThinking = false,
        )
        assertFalse(state.canEnterInput)

        val opponentTurn = state.copy(sideToMove = BLACK)
        assertTrue(opponentTurn.canEnterInput)
    }

    @Test
    fun testSearchReceivesSessionRules() {
        val engine = FirstLegalMoveEngine()
        val viewModel = GameViewModel(engine)
        // Стартовая партия — стандартные правила.
        assertEquals(GameRules.STANDARD.id, engine.lastRules?.id)

        val threeByFour = RulesPresets.threeByFour()
        viewModel.startNewGameWithRules(threeByFour, Seat.WHITE)

        // Поиск после смены расстановки идёт именно по её правилам: плагин
        // пересобирает пресет по id, поэтому сравниваем по id.
        assertEquals(threeByFour.id, engine.lastRules?.id)
        assertEquals(threeByFour.id, viewModel.state.value.cornersRules?.id)
    }

    @Test
    fun testEditorBoardSearchReceivesExactCustomRules() {
        val engine = FirstLegalMoveEngine()
        val viewModel = GameViewModel(engine)
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
            set(8, WHITE_MAN)
            set(58, BLACK_MAN)
            set(61, BLACK_MAN)
        }
        val rules = GameRules.customFromBoard(board)

        viewModel.startNewGameWithBoard(board, Seat.WHITE, rules)

        // До движка доходят именно правила редактора, а не стандартные 3x3:
        // у custom-правил тот же id и те же зоны целей.
        assertEquals(GameRules.CUSTOM_ID, engine.lastRules?.id)
        assertEquals(setOf(63, 55), engine.lastRules?.target(WHITE)?.toSet())
        assertEquals(GameRules.CUSTOM_ID, viewModel.state.value.cornersRules?.id)
        assertEquals(setOf(63, 55), rules.target(WHITE).toSet())
    }

    @Test
    fun testGeneralSettingsSurviveGameRebuild() {
        val previous = GameUiState(
            inputMode = InputMode.BLIND,
            ttsSpeechRate = 1.4f,
            ttsVolume = 0.35f,
            voiceCancelCommand = "отмена",
            voiceRepeatCommand = "повтори",
            phrases = SpeechPhrases(askFrom = "Откуда?"),
            ttsEnabled = true,
            speakWithoutHeadset = true,
            voiceEnabled = true,
            // Временное состояние партии переноситься не должно.
            isBlindMode = true,
            selectedSq = 5,
            message = "старое",
            // Параметры конкретной игры тоже переносятся отдельно.
            level = 5,
            timeBudgetSeconds = 7f,
        )

        val next = GameUiState(currentGame = GameId.CHESS)
            .copyGeneralSettingsFrom(previous)

        assertEquals(InputMode.BLIND, next.inputMode)
        assertEquals(1.4f, next.ttsSpeechRate)
        assertEquals(0.35f, next.ttsVolume)
        assertEquals("отмена", next.voiceCancelCommand)
        assertEquals("повтори", next.voiceRepeatCommand)
        assertEquals("Откуда?", next.phrases.askFrom)
        assertTrue(next.ttsEnabled)
        assertTrue(next.speakWithoutHeadset)
        assertTrue(next.voiceEnabled)

        assertFalse(next.isBlindMode)
        assertNull(next.selectedSq)
        assertNull(next.message)
        assertEquals(3, next.level)
        assertEquals(1.5f, next.timeBudgetSeconds)
    }

    @Test
    fun testEditorOriginFlagIsSetAndCleared() {
        val viewModel = GameViewModel(NoMoveEngine())
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
            set(8, WHITE_MAN)
            set(58, BLACK_MAN)
            set(61, BLACK_MAN)
        }

        viewModel.startNewGameWithBoard(board, Seat.WHITE, GameRules.customFromBoard(board))
        assertNotNull(viewModel.state.value.editorStartConfig)

        // Обычная новая партия — пункт «как сейчас (из редактора)» пропадает.
        viewModel.onNewGameForCurrentGame(Seat.WHITE)
        assertNull(viewModel.state.value.editorStartConfig)
    }
}
