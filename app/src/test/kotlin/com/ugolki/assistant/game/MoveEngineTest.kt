package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Шов между UI и поиском обязан применять правила партии: без этого движок
 * играет по стандартным углам 3x3 даже в расстановке 3x4 или из редактора.
 */
class MoveEngineTest {

    /**
     * Бюджет как в приложении. Нулевой бюджет в шов передавать нельзя:
     * он включает поиск на полную глубину без ограничения времени.
     */
    private val timeBudgetMs = 300L

    /** 5 белых в углу f6-h8 и 1 на f7: по стандартным правилам белые «довели». */
    private fun nearlyFinishedBoard(): Board = Board.empty().apply {
        for (sq in intArrayOf(45, 46, 47, 54, 55, 53)) set(sq, WHITE_MAN)
        for (sq in intArrayOf(0, 8, 9, 16, 17, 26)) set(sq, BLACK_MAN)
    }

    @Test(timeout = 30_000)
    fun testSeamAppliesRulesOfTheSession() = runBlocking {
        val seam = UgolkiMoveEngine()
        val board = nearlyFinishedBoard()

        // Стандартные правила: все белые внутри f6-h8 — хода нет.
        val standard = seam.search(board, WHITE, 0, timeBudgetMs, GameRules.STANDARD)
        assertNull(standard.move)

        // Правила треугольника: f7 вне треугольной цели — ход обязан найтись.
        val triangle = seam.search(board, WHITE, 0, timeBudgetMs, RulesPresets.triangle())
        assertNotNull(triangle.move)
    }

    @Test(timeout = 30_000)
    fun testSeamReuseForSameRulesAndSwitch() = runBlocking {
        val seam = UgolkiMoveEngine()
        val board = Board.initial(RulesPresets.threeByFour())
        val threeByFour = RulesPresets.threeByFour()

        val first = seam.search(board, WHITE, 0, timeBudgetMs, threeByFour)
        val second = seam.search(board, WHITE, 0, timeBudgetMs, threeByFour)
        val switched = seam.search(board, WHITE, 0, timeBudgetMs, GameRules.STANDARD)

        assertNotNull(first.move)
        assertNotNull(second.move)
        assertNotNull(switched.move)
    }
}
