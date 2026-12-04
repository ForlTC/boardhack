package com.ugolki.assistant.engine

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.Evaluator
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.UgolkiEngine
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.engine.WHITE_WINS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(12, rules.menCount(WHITE))
        assertTrue(moves.isNotEmpty())
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))
    }

    @Test
    fun testThreeByFourBlackInitialMoves() {
        val rules = RulesPresets.threeByFour()
        val board = Board.initial(rules)
        val moves = MoveGenerator.generateLegalMoves(board, BLACK)

        assertEquals(12, rules.menCount(BLACK))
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
        assertEquals(6, rules.menCount(WHITE))
        assertEquals(6, rules.menCount(BLACK))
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

    /**
     * Репродукшн бага «перестаёт ходить»: 5 белых в треугольной цели и 1 на f7.
     * f7 лежит внутри стандартного угла f6-h8, поэтому движок со стандартными
     * правилами считал белых доведёнными и не находил хода.
     */
    private fun nearlyFinishedBoard(): Board = Board.empty().apply {
        for (sq in intArrayOf(45, 46, 47, 54, 55, 53)) set(sq, WHITE_MAN)
        for (sq in intArrayOf(0, 8, 9, 16, 17, 26)) set(sq, BLACK_MAN)
    }

    @Test(timeout = 30_000)
    fun testEnginePlaysBySessionRulesNotStandardCorners() {
        val rules = RulesPresets.triangle()
        val board = nearlyFinishedBoard()
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, rules))

        // Стандартные правила: белые «уже в углу» — хода нет.
        val standard = runBlocking {
            UgolkiEngine().search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }
        assertNull(standard.move)

        // Правила треугольника: f7 вне цели — партия продолжается, ход есть.
        val withRules = runBlocking {
            UgolkiEngine(Evaluator(rules = rules))
                .search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }
        assertNotNull(withRules.move)
    }

    @Test(timeout = 30_000)
    fun testEngineUsesCustomEditorTargetsNotStandardCorners() {
        val board = nearlyFinishedBoard()
        val customRules = GameRules.customFromBoard(board)
        assertEquals(ONGOING, GameStatus.checkStatus(board, WHITE, 0, customRules))

        // Стандартные правила считают белых уже пришедшими в угол f6-h8.
        val standard = runBlocking {
            UgolkiEngine().search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }
        assertNull(standard.move)

        // В правилах редактора цель — зеркало стартовых клеток, ход обязан быть.
        val custom = runBlocking {
            UgolkiEngine(Evaluator(rules = customRules))
                .search(board, WHITE, 0, maxDepth = 4, timeBudgetMs = 0)
        }
        assertNotNull(custom.move)
    }

    /**
     * Без лимитов ходов партия заканчивается только доведением шашек. Два
     * слабых тестовых движка (фиксированная глубина 4) могут ходить по кругу
     * — правила повторов нет, поэтому завершённость здесь не проверяем.
     * Проверяем главное: движок ни разу не завис и шашки реально идут в цель.
     */
    @Test(timeout = 240_000)
    fun testFullGame3x4FinishesWithoutStall() {
        val rules = RulesPresets.threeByFour()
        val engine = UgolkiEngine(Evaluator(rules = rules))
        val board = Board.initial(rules)
        var ply = 0
        var stalled = false

        while (ply <= 300) {
            val side = if (ply % 2 == 0) WHITE else BLACK
            val status = GameStatus.checkStatus(board, side, ply, rules)
            if (status != ONGOING) break

            val result = runBlocking {
                engine.search(board, side, ply, maxDepth = 4, timeBudgetMs = 0)
            }
            val move = result.move
            if (move == null) {
                stalled = true
                break
            }
            val man = board.get(move.from)
            board.set(move.from, EMPTY)
            board.set(move.to, man)
            ply++
        }

        assertFalse("движок перестал ходить на полуходе $ply", stalled)
        val whiteInGoal = board.countMenOn(rules.target(WHITE), WHITE_MAN)
        val blackInGoal = board.countMenOn(rules.target(BLACK), BLACK_MAN)
        val totalMen = board.countMan(WHITE_MAN) + board.countMan(BLACK_MAN)
        println(
            "3x4: на полуходе $ply в целях ${whiteInGoal + blackInGoal}/$totalMen " +
                "(белые ${whiteInGoal}, чёрные ${blackInGoal})",
        )
        assertTrue(
            "шашки не идут в цель: на полуходе $ply в целях ${whiteInGoal + blackInGoal}/$totalMen",
            whiteInGoal + blackInGoal >= 10,
        )
    }

    @Test(timeout = 240_000)
    fun testEngineBringsMenInEditorLikeSetup() {
        val rules = RulesPresets.threeByFour()
        val engine = UgolkiEngine(Evaluator(rules = rules))
        // Расстановка «как из редактора»: по 10 шашек зеркально, правила 3x4.
        val board = Board.empty().apply {
            for (sq in intArrayOf(0, 1, 2, 3, 4, 8, 9, 10, 11, 12)) set(sq, WHITE_MAN)
            for (sq in intArrayOf(63, 62, 61, 60, 59, 55, 54, 53, 52, 51)) set(sq, BLACK_MAN)
        }

        fun whiteDistance(b: Board): Int =
            (0 until 64).filter { b.get(it) == WHITE_MAN }
                .sumOf { rules.targetDistance[WHITE][it] }

        val startDistance = whiteDistance(board)
        var ply = 0
        while (ply < 60) {
            val side = if (ply % 2 == 0) WHITE else BLACK
            val result = runBlocking {
                engine.search(board, side, ply, maxDepth = 4, timeBudgetMs = 0)
            }
            assertTrue("движок перестал ходить на полуходе $ply", result.move != null)
            val move = result.move!!
            val man = board.get(move.from)
            board.set(move.from, EMPTY)
            board.set(move.to, man)
            ply++
        }

        assertTrue(
            "белые не приблизились к цели: $startDistance -> ${whiteDistance(board)}",
            whiteDistance(board) < startDistance - 10,
        )
    }
}
