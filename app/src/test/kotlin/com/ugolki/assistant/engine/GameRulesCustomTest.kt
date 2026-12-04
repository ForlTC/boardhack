package com.ugolki.assistant.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesCustomTest {

    @Test
    fun testExplicitTargetsAreIndependentFromOpponentHome() {
        val whiteHome = intArrayOf(0, 1, 8)
        val blackHome = intArrayOf(58, 59, 60)
        val whiteTarget = intArrayOf(63, 62, 55)
        val blackTarget = intArrayOf(5, 4, 3)

        val rules = GameRules.fromZones(
            whiteHome = whiteHome,
            blackHome = blackHome,
            whiteTarget = whiteTarget,
            blackTarget = blackTarget,
            whiteMen = 3,
            blackMen = 3,
        )

        assertEquals(whiteTarget.toSet(), rules.target(WHITE).toSet())
        assertEquals(blackTarget.toSet(), rules.target(BLACK).toSet())
        assertNotEquals(rules.home(BLACK).toSet(), rules.target(WHITE).toSet())
        assertNotEquals(rules.home(WHITE).toSet(), rules.target(BLACK).toSet())

        // Дистанции считаются по явной цели, а не по дому противника.
        assertEquals(0, rules.targetDistance[WHITE][63])
        assertTrue(rules.targetDistance[WHITE][0] > 0)
    }

    @Test
    fun testDifferentMenCountsPerSide() {
        val rules = GameRules.fromZones(
            whiteHome = intArrayOf(0, 1, 2),
            blackHome = intArrayOf(61, 62, 63, 53, 54),
            whiteTarget = intArrayOf(60, 59, 58),
            blackTarget = intArrayOf(2, 1, 0, 8, 16),
            whiteMen = 2,
            blackMen = 4,
        )

        assertEquals(2, rules.menCount(WHITE))
        assertEquals(4, rules.menCount(BLACK))

        val board = rules.initialBoard()
        assertEquals(2, board.countMan(WHITE_MAN))
        assertEquals(4, board.countMan(BLACK_MAN))
    }

    @Test
    fun testCustomFromBoardMirrorsEachSide() {
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
            set(8, WHITE_MAN)
            set(58, BLACK_MAN)
            set(61, BLACK_MAN)
        }

        val rules = GameRules.customFromBoard(board)

        assertEquals(GameRules.CUSTOM_ID, rules.id)
        assertEquals(setOf(0, 8), rules.home(WHITE).toSet())
        assertEquals(setOf(63, 55), rules.target(WHITE).toSet())
        assertEquals(setOf(58, 61), rules.home(BLACK).toSet())
        assertEquals(setOf(5, 2), rules.target(BLACK).toSet())
        assertEquals(2, rules.menCount(WHITE))
        assertEquals(2, rules.menCount(BLACK))
    }

    @Test
    fun testCustomFromBoardRejectsMissingSide() {
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
        }

        assertThrows(IllegalArgumentException::class.java) {
            GameRules.customFromBoard(board)
        }
    }

    @Test
    fun testDuplicateSquareIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GameRules.fromZones(
                whiteHome = intArrayOf(0, 0),
                blackHome = intArrayOf(63),
                whiteTarget = intArrayOf(63),
                blackTarget = intArrayOf(0),
                whiteMen = 2,
                blackMen = 1,
            )
        }
    }

    @Test
    fun testOverlappingTargetsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            GameRules.fromZones(
                whiteHome = intArrayOf(8),
                blackHome = intArrayOf(16),
                whiteTarget = intArrayOf(0, 1),
                blackTarget = intArrayOf(1, 2),
                whiteMen = 1,
                blackMen = 1,
            )
        }
    }
}
