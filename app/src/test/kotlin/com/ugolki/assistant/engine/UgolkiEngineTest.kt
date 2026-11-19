package com.ugolki.assistant.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UgolkiEngineTest {

    @Test
    fun testInitialMovesCount() {
        val board = Board.initial()
        val moves = MoveGenerator.generateLegalMoves(board, WHITE)

        assertEquals(12, moves.size)
        assertEquals(
            listOf(
                "a2-a4",
                "a3-a4",
                "b1-d1",
                "b2-b4",
                "b2-d2",
                "b3-b4",
                "b3-d3",
                "c1-d1",
                "c2-c4",
                "c2-d2",
                "c3-c4",
                "c3-d3"
            ),
            moves.map { it.toNotation() }.sorted()
        )
    }

    @Test
    fun testEmptyBoardRemainsEmpty() {
        val board = Board.empty()

        assertTrue(board.squares.all { it == EMPTY })
        assertEquals(0, board.countMan(WHITE_MAN))
        assertEquals(0, board.countMan(BLACK_MAN))

        board.set(27, WHITE_MAN)
        assertEquals(WHITE_MAN, board.get(27))
        assertEquals(EMPTY, board.get(0))
    }

    @Test
    fun testLoneManCanStepInAllFourDirections() {
        val board = Board.empty()
        board.set(27, WHITE_MAN) // d4

        val moves = MoveGenerator.generateLegalMoves(board, WHITE)
        assertEquals(
            setOf("d4-c4", "d4-e4", "d4-d3", "d4-d5"),
            moves.map { it.toNotation() }.toSet()
        )
    }

    @Test
    fun testMultiJumpChain() {
        val board = Board.empty()
        board.set(0, WHITE_MAN)   // a1
        board.set(8, BLACK_MAN)   // a2
        board.set(24, WHITE_MAN)  // a4

        val moves = MoveGenerator.generateLegalMoves(board, WHITE)
        val destinations = moves.map { it.to }.toSet()

        // a1 -> a3 через a2, затем a3 -> a5 через a4
        assertTrue("Должен быть прыжок на a3 (16)", destinations.contains(16))
        assertTrue("Должен быть двойной прыжок на a5 (32)", destinations.contains(32))
    }

    @Test
    fun testJumpChainHasOneDestinationAndShortestPath() {
        val board = Board.empty()
        for (sq in intArrayOf(0, 8, 1, 10, 17)) board.set(sq, WHITE_MAN) // a1,a2,b1,c2,b3

        val fromA1 = MoveGenerator.generateLegalMoves(board, WHITE).filter { it.from == 0 }

        assertEquals(fromA1.size, fromA1.map { it.to }.toSet().size)
        val c1 = fromA1.first { it.to == 2 }
        assertEquals(listOf(0, 2), c1.path)
        assertTrue(fromA1.any { it.to == 18 }) // a1 -> a3 -> c3
    }

    @Test
    fun testJumpChainCannotEndOnOrigin() {
        val board = Board.empty()
        for (sq in intArrayOf(0, 8, 17, 10, 1)) board.set(sq, WHITE_MAN)

        val fromA1 = MoveGenerator.generateLegalMoves(board, WHITE).filter { it.from == 0 }

        assertFalse(fromA1.any { it.from == it.to })
        assertTrue(fromA1.any { it.to == 2 })
        assertTrue(fromA1.any { it.to == 18 })
    }

    @Test
    fun testPerftInitialPosition() {
        val expected = longArrayOf(12, 144, 2784, 53824, 1135552)

        for (depth in 1..expected.size) {
            val board = Board.initial()
            assertEquals(
                "perft depth $depth",
                expected[depth - 1],
                perft(board, WHITE, depth)
            )
        }
    }

    @Test
    fun testEvaluatorMatchesReferenceAtStart() {
        val board = Board.initial()
        val evaluator = Evaluator()

        assertEquals(5, evaluator.evaluate(board, WHITE))
        assertEquals(5, evaluator.evaluate(board, BLACK))
    }

    @Test
    fun testRule40PliesHomeCheck() {
        val board = Board.initial()

        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 79))
        assertEquals(DRAW, GameStatus.checkStatus(board, WHITE, 80))
    }

    @Test
    fun testStatusUsesActualPieceCount() {
        val board = Board.empty()
        board.set(45, WHITE_MAN) // f6, клетка дома чёрных

        assertEquals(WHITE_WINS, GameStatus.checkStatus(board, WHITE, 0))
    }

    @Test
    fun testSearchReturnsNoMoveForFinishedGame() {
        val board = Board.empty()
        for (sq in BLACK_HOME) board.set(sq, WHITE_MAN)

        val result = runBlocking { UgolkiEngine().search(board, WHITE, plyCount = 0, maxDepth = 3) }

        assertNull(result.move)
    }

    @Test
    fun testEngineMatchesReferenceScores() = runBlocking {
        val engine = UgolkiEngine()

        val depth4 = engine.search(Board.initial(), WHITE, plyCount = 0, maxDepth = 4)
        assertNotNull(depth4.move)
        assertEquals(5, depth4.score)
        assertEquals(4, depth4.depth)
        assertTrue(
            depth4.move!!.toNotation() in
                setOf("b2-d2", "b2-b4", "c2-c4", "b3-d3")
        )

        val depth5 = engine.search(Board.initial(), WHITE, plyCount = 0, maxDepth = 5)
        assertNotNull(depth5.move)
        assertEquals(395, depth5.score)
        assertEquals(5, depth5.depth)
        assertTrue(depth5.move!!.toNotation() in setOf("c2-c4", "b3-d3"))
    }

    @Test
    fun testEngineDoesNotMutateInputBoard() = runBlocking {
        val board = Board.initial()
        val before = board.squares.copyOf()

        UgolkiEngine().findBestMove(board, WHITE, plyCount = 0, maxDepth = 3)

        assertArrayEquals(before, board.squares)
    }

    private fun perft(board: Board, side: Int, depth: Int): Long {
        if (depth == 0) return 1L

        val moves = MoveGenerator.generateLegalMoves(board, side)
        var total = 0L
        for (move in moves) {
            val man = board.get(move.from)
            board.set(move.from, EMPTY)
            board.set(move.to, man)

            total += perft(board, opponentOf(side), depth - 1)

            board.set(move.to, EMPTY)
            board.set(move.from, man)
        }
        return total
    }
}
