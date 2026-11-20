package com.ugolki.assistant.engine

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Замер движка на реальном устройстве. Запуск:
 *
 *   ./gradlew connectedDebugAndroidTest
 *   ./android_sdk/platform-tools/adb logcat -d -s UgolkiBench:I
 */
@RunWith(AndroidJUnit4::class)
class EngineBenchmarkTest {

    @Test
    fun benchmarkSearchBudgets() = runBlocking {
        val engine = UgolkiEngine()

        // Прогрев JIT и таблицы.
        engine.search(Board.initial(), WHITE, 0, MAX_PLY, 100)

        for (budget in longArrayOf(250, 500, 1_000, 1_500, 3_000)) {
            val result = engine.search(
                board = Board.initial(),
                sideToMove = WHITE,
                plyCount = 0,
                maxDepth = MAX_PLY,
                timeBudgetMs = budget,
            )
            Log.i(
                TAG,
                "budget=${budget}ms depth=${result.depth} nodes=${result.nodes} " +
                    "time=${result.elapsedMs}ms score=${result.score} " +
                    "move=${result.move?.toNotation()} ttHits=${result.ttHits}",
            )
            assertNotNull(result.move)
            assertTrue(result.depth >= 1)
        }
    }

    @Test
    fun benchmarkFixedDepthAndPerft() = runBlocking {
        val engine = UgolkiEngine()

        for (depth in intArrayOf(4, 5, 6)) {
            val result = engine.search(
                board = Board.initial(),
                sideToMove = WHITE,
                plyCount = 0,
                maxDepth = depth,
                timeBudgetMs = 0,
            )
            Log.i(
                TAG,
                "fixed depth=$depth nodes=${result.nodes} time=${result.elapsedMs}ms " +
                    "score=${result.score} move=${result.move?.toNotation()}",
            )
            assertEquals(depth, result.depth)
        }

        // Золотые оценки эталона на фиксированной глубине.
        val depth4 = engine.search(Board.initial(), WHITE, 0, 4, 0)
        val depth5 = engine.search(Board.initial(), WHITE, 0, 5, 0)
        assertEquals(5, depth4.score)
        assertEquals(395, depth5.score)

        val started = System.nanoTime()
        val nodes = perft(Board.initial(), WHITE, 4)
        val elapsed = (System.nanoTime() - started) / 1_000_000
        Log.i(TAG, "perft depth=4 nodes=$nodes time=${elapsed}ms")
        assertEquals(53_824L, nodes)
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

    private companion object {
        const val TAG = "UgolkiBench"
    }
}
