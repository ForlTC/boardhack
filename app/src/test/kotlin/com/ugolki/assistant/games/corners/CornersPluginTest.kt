package com.ugolki.assistant.games.corners

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.engine.SearchResult
import com.ugolki.assistant.game.MoveEngine
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.SavedGameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

private class StubMoveEngine(
    private val move: Move? = null,
) : MoveEngine {
    var lastBoard: Board? = null
        private set
    var lastRules: GameRules? = null
        private set

    override suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
        rules: GameRules,
    ): SearchResult {
        lastBoard = board
        lastRules = rules
        return SearchResult(move = move, score = 0, depth = 4)
    }
}

class CornersPluginTest {

    private val plugin = CornersPlugin(CornersEngineAdapter(StubMoveEngine()))

    @Test
    fun testPluginMetadata() {
        assertEquals(GameId.CORNERS, plugin.id)
        assertEquals("Уголки", plugin.displayName)
        assertEquals(8, plugin.boardSize)
        assertTrue(plugin.available)
        assertTrue(plugin.defaultRulesId().isNotEmpty())
        assertTrue(plugin.presetOptions().isNotEmpty())
    }

    @Test
    fun testStartStandardSession() {
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "standard"),
        )
        assertEquals(GameRules.STANDARD.id, session.cornersRules?.id)
        assertEquals(18, session.cells.count { it != null })
        assertEquals(WHITE, session.sideToMove)
        assertTrue(session.legalMoves().isNotEmpty())
    }

    @Test
    fun testStartPresetSessionById() {
        val threeByFour = RulesPresets.threeByFour()
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = threeByFour.id),
        )
        // Пресет пересобирается по id (новый экземпляр с теми же зонами).
        assertEquals(threeByFour.id, session.cornersRules?.id)
        assertEquals(24, session.cells.count { it != null })
    }

    @Test
    fun testStartCustomSessionFromEditorCells() {
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
            set(63, com.ugolki.assistant.engine.BLACK_MAN)
        }
        val session = plugin.startSession(
            GameStartConfig(
                seat = Seat.WHITE,
                rulesId = GameRules.CUSTOM_ID,
                startCells = board.snapshot().toList(),
            ),
        )
        val rules = session.cornersRules
        assertEquals(GameRules.CUSTOM_ID, rules?.id)
        assertEquals(setOf(63), rules?.target(WHITE)?.toSet())
    }

    @Test
    fun testPieceViews() {
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "standard"),
        )
        val whiteMan = session.cells[0]
        assertNotNull(whiteMan)
        assertEquals(PieceType.MAN, whiteMan!!.type)
        assertEquals(com.ugolki.assistant.engine.WHITE, whiteMan.side)
        assertNull(session.cells[40]) // середина доски пуста
        assertEquals(18, session.cells.count { it != null })
    }

    @Test
    fun testSaveRestoreRoundTrip() = runBlocking {
        val original = plugin.startSession(
            GameStartConfig(seat = Seat.BLACK, rulesId = "3x4"),
        )
        val opponentMove = original.legalMoves().first()
        original.apply(opponentMove)
        val engineReply = original.legalMoves().first()
        original.apply(engineReply)

        val saved = original.saveState()
        assertTrue(saved.seatBlack)
        assertEquals("3x4", saved.rulesId)
        assertEquals(2, saved.moves.size)

        val restored = plugin.restoreSession(saved)
        assertNotNull(restored)
        assertEquals(original.plyCount, restored!!.plyCount)
        assertEquals(original.sideToMove, restored.sideToMove)
        assertEquals(original.lastMove, restored.lastMove)
        assertEquals(original.cells, restored.cells)
        assertEquals(original.moves, restored.moves)
    }

    @Test
    fun testRestoreRejectsCorruptHistory(): Unit = runBlocking {
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "standard",
            startCells = null,
            moves = listOf(0 to 63), // невозможный ход
        )
        assertNull(plugin.restoreSession(saved))
        assertNull(plugin.restoreSession(null))
        assertNull(
            plugin.restoreSession(
                SavedGameState(false, false, "standard", null, emptyList()),
            ),
        )
    }

    @Test
    fun testEngineAdapterPassesPositionAndRules(): Unit = runBlocking {
        val engineMove = MoveGeneratorHelper.firstLegal()
        val stub = StubMoveEngine(move = engineMove)
        val adapter = CornersEngineAdapter(stub)
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "standard"),
        )

        val result = adapter.search(session.positionSnapshot(), session.sideToMove, 0, 100L)

        assertEquals(engineMove.from, result.move?.from)
        assertEquals(engineMove.to, result.move?.to)
        assertEquals(4, result.depth)
        assertEquals(GameRules.STANDARD, stub.lastRules)
        // Доска из позиции дошла до движка: стартовая расстановка 18 шашек.
        assertEquals(18, stub.lastBoard!!.snapshot().count { it != 0 })
    }

    @Test
    fun testVoiceResolutionThroughAdapter() {
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "standard"),
        )
        val first = session.legalMoves().first()
        val input = "${Seat.WHITE.userSquareName(first.from)} ${Seat.WHITE.userSquareName(first.to)}"
        val resolution = session.resolveVoiceInput(listOf(" лишние слова $input и ещё "))
        assertTrue(resolution is com.ugolki.assistant.games.core.VoiceMoveResolution.Applied)
        assertEquals(first.to, (resolution as com.ugolki.assistant.games.core.VoiceMoveResolution.Applied).move.to)
        assertTrue(session.resolveVoiceInput(listOf("бред")) is
            com.ugolki.assistant.games.core.VoiceMoveResolution.NotUnderstood)
    }

    @Test
    fun testUndoAndTargetCells() {
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "standard"),
        )
        session.apply(session.legalMoves().first())
        assertTrue(session.undo())
        assertEquals(0, session.plyCount)

        val targets = plugin.legalTargetCells(session, WHITE)
        assertEquals(GameRules.STANDARD.target(WHITE).toSet(), targets)
        assertFalse(targets.isEmpty())
    }
}

/** Помощник для первого легального хода начальной позиции. */
private object MoveGeneratorHelper {
    private val generator = com.ugolki.assistant.engine.MoveGenerator

    fun firstLegal(): Move = generator.generateLegalMoves(Board.initial(), WHITE).first()
}
