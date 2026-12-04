package com.ugolki.assistant.data

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class GameRulesRestoreTest {

    @Test
    fun testCustomRulesAreRestoredFromStartBoard() {
        val board = Board.empty().apply {
            set(0, WHITE_MAN)
            set(8, WHITE_MAN)
            set(58, BLACK_MAN)
            set(61, BLACK_MAN)
        }

        val rules = rulesForSavedGame(GameRules.CUSTOM_ID, board)!!

        assertEquals(GameRules.CUSTOM_ID, rules.id)
        assertEquals(setOf(0, 8), rules.home(WHITE).toSet())
        assertEquals(setOf(63, 55), rules.target(WHITE).toSet())
        assertEquals(setOf(58, 61), rules.home(BLACK).toSet())
        assertEquals(setOf(5, 2), rules.target(BLACK).toSet())
    }

    @Test
    fun testCustomRulesRequireStartBoard() {
        assertNull(rulesForSavedGame(GameRules.CUSTOM_ID, null))
    }

    @Test
    fun testCorruptedCustomBoardIsRejected() {
        val onlyWhite = Board.empty().apply { set(0, WHITE_MAN) }

        assertNull(rulesForSavedGame(GameRules.CUSTOM_ID, onlyWhite))
    }

    @Test
    fun testPresetRulesAreRestoredById() {
        assertSame(GameRules.STANDARD, rulesForSavedGame("standard", null))
        assertEquals("3x4", rulesForSavedGame("3x4", null)?.id)
        assertEquals("triangle", rulesForSavedGame("triangle", null)?.id)
    }

    @Test
    fun testUnknownRulesIdIsRejected() {
        assertNull(rulesForSavedGame("unknown", null))
    }
}
