package com.ugolki.assistant.games.draughts

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Спайк Этапа 0: py-draughts через Chaquopy на устройстве.
 * Проверяет корректность правил русских шашек через мост и замеряет
 * производительность SimpleEngine (вариант russian).
 * Логи под тегом UgolkiBench: adb logcat -d -s UgolkiBench:I
 */
@RunWith(AndroidJUnit4::class)
class DraughtsSpikeTest {

    private lateinit var bridge: DraughtsPythonBridge

    @Before
    fun setUp() {
        if (!Python.isStarted()) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            Python.start(AndroidPlatform(context))
        }
        bridge = DraughtsPythonBridge()
    }

    private fun log(msg: String) = Log.i(TAG, msg)

    @Test
    fun testSquareMapping() {
        val names = bridge.squareNames("russian")
        assertEquals(32, names.size)
        log("russian square map: " + names.withIndex().joinToString(" ") { "${it.index + 1}=${it.value}" })
    }

    @Test
    fun testInitialPosition() {
        val moves = bridge.legalMoves(null, "russian")
        log("russian initial legal moves (${moves.size}): $moves")
        assertTrue(moves.isNotEmpty())
        assertTrue(moves.all { !it.contains('x') }) // в начале взятий нет
        assertTrue(moves.all { it.length in 3..5 }) // формат "31-27"
    }

    @Test
    fun testMoveRoundTrip() {
        val moves = bridge.legalMoves(null, "russian")
        val newFen = bridge.makeMove("", "russian", moves[0])
        log("after ${moves[0]}: $newFen")
        assertTrue(newFen.startsWith("B:"))
        val status = bridge.status(newFen, "russian")
        assertEquals(false, status.gameOver)
        assertEquals("B", status.sideToMove)
    }

    @Test
    fun testMandatoryCapture() {
        // Белая шашка 14 (E5), чёрная 18 (F4), белые ходят — взятие назад 14x22
        // обязательно (правило русских шашек, фикстура из test_russian_board.py)
        val moves = bridge.legalMoves("W:W14:B18", "russian")
        log("capture position moves: $moves")
        assertTrue(moves.isNotEmpty())
        assertTrue(
            "взятие обязательно, легальных ходов с взятием: $moves",
            moves.all { it.contains('x') },
        )
        val newFen = bridge.makeMove("W:W14:B18", "russian", moves[0])
        log("fen after capture: $newFen")
        assertTrue("чёрная шашка снята, новый FEN: $newFen", !newFen.contains("18"))
    }

    @Test
    fun testKingMobility() {
        // Дамка ходит на любое расстояние: белая дамка 14 при пустых чёрных
        // (пустая секция чёрных пишется с двоеточием — ":B")
        val kingMoves = bridge.legalMoves("W:WK14:B", "russian")
        log("damka moves (${kingMoves.size}): $kingMoves")
        assertTrue("дамка должна иметь ходы на любую глубину", kingMoves.size >= 8)
    }

    @Test
    fun testEngineBenchmark() {
        // Производительность SimpleEngine (russian) на устройстве
        for (depth in 1..6) {
            val t0 = System.nanoTime()
            val move = bridge.bestMove("", "russian", depth, null)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000
            log("SimpleEngine russian depth=$depth: ${move ?: "-"} за ${elapsedMs} мс")
            assertTrue(elapsedMs < 60_000)
        }
        // Ограничение по времени вместо глубины (как будет в уровнях сложности)
        val t0 = System.nanoTime()
        val move = bridge.bestMove("", "russian", 99, 1.0)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000
        log("SimpleEngine russian time=1.0s: ${move ?: "-"} за ${elapsedMs} мс")
        assertTrue("лимит времени должен соблюдаться", elapsedMs < 5000)
    }

    private companion object {
        const val TAG = "UgolkiBench"
    }
}
