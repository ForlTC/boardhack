package com.ugolki.assistant.games.draughts

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GamePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Сессия шашек на устройстве: настоящие правила py-draughts + SimpleEngine
 * через [DraughtsEnginePort]. Логи: adb logcat -d -s UgolkiBench:I
 */
@RunWith(AndroidJUnit4::class)
class DraughtsSessionBenchTest {

    private lateinit var api: DraughtsPythonBridge

    @Before
    fun setUp() {
        if (!Python.isStarted()) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            Python.start(AndroidPlatform(context))
        }
        api = DraughtsPythonBridge()
    }

    private fun log(msg: String) = Log.i(TAG, msg)

    @Test
    fun testSessionOnDevice() {
        val session = DraughtsSession(seat = Seat.WHITE, variant = "russian", api = api)
        assertEquals(24, session.cells.count { it != null })
        assertEquals("W", api.status(api.initialFen("russian"), "russian").sideToMove)

        val moves = session.legalMoves()
        log("russian initial legal (${moves.size}): ${moves.map { it.path }}")
        assertTrue(moves.isNotEmpty())

        // Ход белых → очередь чёрных.
        val first = moves.first()
        assertTrue(session.apply(first) is com.ugolki.assistant.games.core.SessionApplyResult.Applied)
        assertEquals(1, session.plyCount)
        assertEquals(com.ugolki.assistant.engine.BLACK, session.sideToMove)
        log("after ${first.from}->${first.to}: side=${session.sideToMove}, ply=${session.plyCount}")

        // Отмена возвращает стартовую позицию.
        assertTrue(session.undo())
        assertEquals(0, session.plyCount)
        assertEquals(com.ugolki.assistant.engine.WHITE, session.sideToMove)

        // Сохранение/восстановление по кругу.
        session.apply(moves.first())
        val saved = session.saveState()
        val restored = kotlinx.coroutines.runBlocking {
            DraughtsSession.restore(saved, api)
        }
        assertNotNull(restored)
        assertEquals(session.plyCount, restored!!.plyCount)
        assertEquals(session.cells, restored.cells)
        log("restore roundtrip ok: ply=${restored.plyCount}")
    }

    @Test
    fun testSimpleEngineThroughPort() = kotlinx.coroutines.runBlocking {
        val port = DraughtsEnginePort(api)
        val session = DraughtsSession(seat = Seat.WHITE, variant = "russian", api = api)

        for (depth in 1..5) {
            port.setLevel(depth)
            val t0 = System.nanoTime()
            val result = port.search(
                session.positionSnapshot(),
                sideToMove = session.sideToMove,
                plyCount = 0,
                timeLimitMs = 3000L,
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000
            log("SimpleEngine depth=$depth: ${result.move?.from}->${result.move?.to} за ${elapsedMs} мс")
            assertTrue(elapsedMs < 10_000)
            if (depth >= 4) assertNotNull(result.move)
        }
    }

    private companion object {
        const val TAG = "UgolkiBench"
    }
}
