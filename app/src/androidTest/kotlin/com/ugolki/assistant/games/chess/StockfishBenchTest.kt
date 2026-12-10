package com.ugolki.assistant.games.chess

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ugolki.assistant.games.core.GamePosition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Инструментальный бенчмарк Stockfish на устройстве: процесс запускается
 * из nativeLibraryDir, ищет на бюджетах времени. Логи под тегом UgolkiBench:
 * adb logcat -d -s UgolkiBench:I
 */
@RunWith(AndroidJUnit4::class)
class StockfishBenchTest {

    private fun binaryPath(): String {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        return File(context.applicationInfo.nativeLibraryDir, "libstockfish.so").absolutePath
    }

    @Test
    fun testStockfishSearchBudgets() {
        runBlocking {
        val service = StockfishService(binaryPath())
        try {
            val start = GamePosition.Chess(CHESS_START_FEN, emptyList())

            for (movetime in longArrayOf(300L, 1000L, 1500L)) {
                val t0 = System.nanoTime()
                val result = service.search(start, sideToMove = 0, plyCount = 0, timeBudgetMs = movetime)
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000
                Log.i(TAG, "stockfish movetime=${movetime}ms: ${result.move?.toUci()} depth=${result.depth} за ${elapsedMs} мс")
                assertTrue(elapsedMs < movetime + 5000)
                assertNotNull(result.move)
            }

            // Несколько поисков подряд — процесс живёт и переиспользуется.
            val mid = GamePosition.Chess(
                CHESS_START_FEN,
                listOf("e2e4", "e7e5", "g1f3"),
            )
            val reply = service.search(mid, sideToMove = 1, plyCount = 3, timeBudgetMs = 500L)
            Log.i(TAG, "stockfish after e4 e5 Nf3: ${reply.move?.toUci()} depth=${reply.depth}")
            assertNotNull(reply.move)
        } finally {
            service.shutdown()
        }
    }
    }

    @Test
    fun testStockfishLevelsLadder() {
        runBlocking {
            val service = StockfishService(binaryPath())
            try {
                val start = GamePosition.Chess(CHESS_START_FEN, emptyList())
                val depths = mutableMapOf<Int, Int>()
                for (level in 1..5) {
                    service.setLevel(level)
                    val result = service.search(
                        start,
                        sideToMove = 0,
                        plyCount = 0,
                        timeBudgetMs = 1000L,
                    )
                    Log.i(TAG, "stockfish level=$level best: ${result.move?.toUci()} depth=${result.depth}")
                    assertNotNull("уровень $level не вернул ход", result.move)
                    depths[level] = result.depth
                }

                // Уровень 1 ограничен глубиной 1 (допускаем 2 из-за info-строк).
                assertTrue(
                    "уровень 1 слишком глубокий: ${depths[1]}",
                    depths.getValue(1) <= 2,
                )
                // Уровень 5 на 1 секунде должен достигать глубины 8+.
                assertTrue(
                    "уровень 5 слишком мелкий: ${depths[5]}",
                    depths.getValue(5) >= 8,
                )
            } finally {
                service.shutdown()
            }
        }
    }

    @Test
    fun testStockfishSkillOnlyLevels() {
        runBlocking {
            val service = StockfishService(binaryPath())
            try {
                // Skill Level — единственный механизм силы; проверяем, что
                // уровни вообще отвечают ходом при выключенном UCI_LimitStrength.
                for (level in 1..5) {
                    service.setLevel(level)
                    val result = service.search(
                        GamePosition.Chess(CHESS_START_FEN, emptyList()),
                        sideToMove = 0,
                        plyCount = 0,
                        timeBudgetMs = 500L,
                    )
                    Log.i(TAG, "stockfish skill level=$level best: ${result.move?.toUci()} depth=${result.depth}")
                    assertNotNull("уровень $level не вернул ход", result.move)
                }
            } finally {
                service.shutdown()
            }
        }
    }

    private companion object {
        const val TAG = "UgolkiBench"
    }
}
