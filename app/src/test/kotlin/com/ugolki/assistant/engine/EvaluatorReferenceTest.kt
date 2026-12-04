package com.ugolki.assistant.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Оценка должна совпадать с эталоном `damka/src/corners/eval.ts`:
 * стоимости шашек + отстающая шашка + темп. В эталоне нет бонусов за
 * занятые клетки цели и штрафов за пустые — эти термы сворачивались в
 * скрытый вес «+800 за лишнюю шашку в доме соперника» и в несимметричных
 * позициях меняли знак оценки.
 *
 * Тест не привязан к конкретным числам таблиц: ожидаемое значение
 * считается по эталонной формуле из публичной [Evaluator.costOf], поэтому
 * проверяется именно структура оценки, а не таблицы расстояний.
 */
class EvaluatorReferenceTest {

    private val rules = GameRules.STANDARD
    private val evaluator = Evaluator(rules = rules)

    private fun boardOf(cells: Map<Int, Int>): Board = Board.empty().apply {
        cells.forEach { (sq, man) -> set(sq, man) }
    }

    /** Эталонная формула eval.ts нашими же таблицами стоимостей. */
    private fun reference(cells: Map<Int, Int>, sideToMove: Int): Int {
        var blackCost = 0
        var whiteCost = 0
        var blackMax = 0
        var whiteMax = 0
        cells.forEach { (sq, man) ->
            if (man == WHITE_MAN) {
                val cost = evaluator.costOf(WHITE, sq)
                whiteCost += cost
                if (cost > whiteMax) whiteMax = cost
            } else {
                val cost = evaluator.costOf(BLACK, sq)
                blackCost += cost
                if (cost > blackMax) blackMax = cost
            }
        }
        val straggler = (blackMax - whiteMax) * evaluatorStragglerPercent() / 100
        val score = blackCost - whiteCost + straggler
        return (if (sideToMove == WHITE) score else -score) + 5
    }

    /** Процент отстающей шашки — как в Evaluator. */
    private fun evaluatorStragglerPercent(): Int = 50

    private fun assertMatchesReference(cells: Map<Int, Int>, sideToMove: Int) {
        val expected = reference(cells, sideToMove)
        assertEquals(
            "позиция ${cells.entries.joinToString { "${it.value}@${it.key}" }}",
            expected,
            evaluator.evaluate(boardOf(cells), sideToMove),
        )
    }

    @Test
    fun testMirrorPositionIsTempoOnly() {
        // Зеркальная позиция: стоимости равны, остаётся только темп.
        assertEquals(
            5,
            evaluator.evaluate(
                boardOf(mapOf(sq("a1") to WHITE_MAN, sq("h8") to BLACK_MAN)),
                WHITE,
            ),
        )
    }

    @Test
    fun testStructureMatchesReferenceOnManyPositions() {
        val positions = listOf(
            mapOf(sq("a1") to WHITE_MAN, sq("h8") to BLACK_MAN),
            mapOf(sq("d4") to WHITE_MAN, sq("h8") to BLACK_MAN),
            mapOf(sq("f6") to WHITE_MAN, sq("a1") to BLACK_MAN),
            // Несимметричная: белый вошёл в дом чёрных, чёрный — нет.
            mapOf(sq("f6") to WHITE_MAN, sq("d4") to BLACK_MAN),
            mapOf(
                sq("a1") to WHITE_MAN, sq("a2") to WHITE_MAN, sq("a3") to WHITE_MAN,
                sq("b1") to WHITE_MAN, sq("h8") to BLACK_MAN,
            ),
            Board.initial().snapshot().toList().mapIndexedNotNull { index, man ->
                if (man == 0) null else index to man
            }.toMap(),
        )
        positions.forEach { cells ->
            assertMatchesReference(cells, WHITE)
            assertMatchesReference(cells, BLACK)
        }
    }

    /**
     * Оценка обязана отличать «своя шашка в чужом доме» от «шашка вне
     * дома»: без разницы движок перестаёт входить в цель.
     */
    @Test
    fun testEnteringTargetImprovesScore() {
        val outside = mapOf(sq("d4") to WHITE_MAN, sq("h8") to BLACK_MAN)
        val inside = mapOf(sq("f6") to WHITE_MAN, sq("h8") to BLACK_MAN)
        val scoreOutside = evaluator.evaluate(boardOf(outside), WHITE)
        val scoreInside = evaluator.evaluate(boardOf(inside), WHITE)
        assertTrue(
            "вход в цель должен улучшать оценку: $scoreOutside → $scoreInside",
            scoreInside > scoreOutside,
        )
    }

    @Test
    fun testMoveGainMatchesCostTable() {
        val from = sq("a1")
        val to = sq("a2")
        assertEquals(
            evaluator.costOf(WHITE, from) - evaluator.costOf(WHITE, to),
            evaluator.moveGain(WHITE, from, to),
        )
    }

    @Test
    fun testCustomRulesAreUsed() {
        // Произвольные дома: таблицы строятся из правил, а не из стандарта.
        val custom = GameRules.fromHomes(
            whiteHome = intArrayOf(0, 1, 2, 8, 9, 10),
            blackHome = intArrayOf(53, 54, 55, 61, 62, 63),
            id = "custom-test",
        )
        val customEvaluator = Evaluator(rules = custom)
        val board = Board.empty()
        board.set(0, WHITE_MAN)
        board.set(63, BLACK_MAN)
        // Зеркальная позиция на произвольных зонах: тоже только темп.
        assertEquals(5, customEvaluator.evaluate(board, WHITE))
        assertTrue("расстояние до цели зависит от правил", customEvaluator.costOf(WHITE, 0) > 0)
    }

    private fun sq(name: String): Int {
        require(name.length == 2) { "клетка вида e2" }
        return (name[1] - '1') * 8 + (name[0] - 'a')
    }
}