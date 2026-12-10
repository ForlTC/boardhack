package com.ugolki.assistant.games.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Лестница уровней шахмат должна быть монотонной: сила задаётся только
 * Skill Level, а глубина на низких уровнях ограничивается всё слабее.
 */
class ChessLevelsTest {

    @Test
    fun skillGrowsStrictlyWithLevel() {
        val skills = (1..5).map(ChessLevels::skillFor)
        assertEquals(listOf(0, 5, 10, 15, 20), skills)
        for (i in 1 until skills.size) {
            assertTrue("Skill не растёт: $skills", skills[i] > skills[i - 1])
        }
    }

    @Test
    fun depthCapWeakensWithLevel() {
        val caps = (1..5).map(ChessLevels::depthCapFor)
        assertEquals(listOf(1, 2, 4, 0, 0), caps)
        // 0 — «без ограничения», поэтому 4 < 0 по силе.
        assertTrue(caps[0] < caps[1])
        assertTrue(caps[1] < caps[2])
        assertEquals(0, caps[3])
        assertEquals(0, caps[4])
    }

    @Test
    fun levelAccessorsClampOutOfRange() {
        assertEquals(ChessLevels.skillFor(1), ChessLevels.skillFor(0))
        assertEquals(ChessLevels.skillFor(5), ChessLevels.skillFor(9))
        assertEquals(1, ChessLevels.depthCapFor(-3))
        assertEquals(0, ChessLevels.depthCapFor(42))
    }

    @Test
    fun defaultLevelIsInsideLadder() {
        assertTrue(ChessLevels.DEFAULT_LEVEL in 1..5)
        assertEquals(5, ChessLevels.LEVEL_NAMES.size)
    }
}
