package com.ugolki.assistant.engine

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.UgolkiEngine
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NonStandardRulesTest {

    @Test
    fun testThreeByFourInitialMoves() {
        val rules = RulesPresets.threeByFour()
        val board = Board.initial(rules)
        val moves = MoveGenerator.generateLegalMoves(board, WHITE)

        // Дом белых: 3 строки x 4 колонки = 12 клеток, 12 шашек.
        // Каждая шашка может stepping на соседние пустые клетки.
        assertEquals(12, rules.menPerSide)
        assertTrue(moves.isNotEmpty())
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))
    }

    @Test
    fun testThreeByFourBlackInitialMoves() {
        val rules = RulesPresets.threeByFour()
        val board = Board.initial(rules)
        val moves = MoveGenerator.generateLegalMoves(board, BLACK)

        assertEquals(12, rules.menPerSide)
        assertTrue(moves.isNotEmpty())
    }

    @Test
    fun testThreeByFourEngineFindsMove() {
        val rules = RulesPresets.threeByFour()
        val board = Board.initial(rules)
        val engine = UgolkiEngine()
        val result = runBlocking {
            engine.search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }

        assertTrue(result.move != null)
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))
    }

    @Test
    fun testTriangleInitialMoves() {
        val rules = RulesPresets.triangle()
        val board = Board.initial(rules)
        val moves = MoveGenerator.generateLegalMoves(board, WHITE)

        // Дом белых: треугольник 6 клеток, 6 шашек.
        assertEquals(6, rules.menPerSide)
        assertTrue(moves.isNotEmpty())
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))
    }

    @Test
    fun testTriangleEngineFindsMove() {
        val rules = RulesPresets.triangle()
        val board = Board.initial(rules)
        val engine = UgolkiEngine()
        val result = runBlocking {
            engine.search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }

        assertTrue(result.move != null)
    }

    @Test
    fun testThreeByFourHomeZonesAreCorrect() {
        val rules = RulesPresets.threeByFour()

        // Белый дом: строки 0-2 (a1-d3), колонки 0-3.
        val expectedWhiteHome = buildList {
            for (row in 0..2) {
                for (col in 0..3) add(row * 8 + col)
            }
        }.toIntArray()
        assertEquals(expectedWhiteHome.toSet(), rules.home(WHITE).toSet())

        // Чёрный дом: строки 5-7 (e6-h8), колонки 4-7.
        val expectedBlackHome = buildList {
            for (row in 5..7) {
                for (col in 4..7) add(row * 8 + col)
            }
        }.toIntArray()
        assertEquals(expectedBlackHome.toSet(), rules.home(BLACK).toSet())

        // Цели — дома противника.
        assertEquals(rules.home(BLACK).toSet(), rules.target(WHITE).toSet())
        assertEquals(rules.home(WHITE).toSet(), rules.target(BLACK).toSet())
    }

    @Test
    fun testThreeByFourAllWhiteHomeCellsAreTargetForBlack() {
        val rules = RulesPresets.threeByFour()
        val board = Board.initial(rules)

        // Все белые шашки должны иметь возможность дойти до дома чёрных.
        val whiteHome = rules.home(WHITE)
        val blackTarget = rules.target(BLACK)
        for (sq in whiteHome) {
            assertTrue("cell $sq should be black target", blackTarget.contains(sq))
        }
    }

    @Test
    fun testThreeByFourWinWhenAllInTarget() {
        val rules = RulesPresets.threeByFour()
        // Доска: все белые шашки в доме чёрных, все чёрные в доме белых -> ничья.
        val board = Board.empty().apply {
            for (sq in rules.home(BLACK)) set(sq, WHITE_MAN)
            for (sq in rules.home(WHITE)) set(sq, BLACK_MAN)
        }
        assertEquals(DRAW, GameStatus.checkStatus(board, WHITE, 0, rules))
        assertEquals(DRAW, GameStatus.checkStatus(board, BLACK, 0, rules))
    }

    @Test
    fun testStandardRulesStillWork() {
        val rules = GameRules.STANDARD
        val board = Board.initial(rules)
        val moves = MoveGenerator.generateLegalMoves(board, WHITE)
        assertEquals(12, moves.size) // 12 открывающих ходов
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))
    }
}
