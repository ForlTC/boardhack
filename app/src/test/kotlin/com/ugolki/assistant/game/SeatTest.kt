package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK_HOME
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.WHITE_HOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeatTest {

    @Test
    fun testTransformsAreInvolutionsForAllSquares() {
        for (seat in Seat.values()) {
            for (sq in 0 until 64) {
                assertEquals(sq, seat.toEngine(seat.toUser(sq)))
                assertEquals(sq, seat.toUser(seat.toEngine(sq)))
            }
        }
    }

    @Test
    fun testVisualTopLeftCorner() {
        // Визуальная верхняя левая клетка — это пользовательская строка 8,
        // столбец a, то есть userSq = 56.
        assertEquals(56, Seat.WHITE.toEngine(56))
        assertEquals(7, Seat.BLACK.toEngine(56))
    }

    @Test
    fun testUserHomeIsAlwaysBottomLeft() {
        val userHome = buildList {
            for (row in 0..2) {
                for (col in 0..2) add(row * 8 + col)
            }
        }
        assertEquals(WHITE_HOME.toSet(), userHome.map { Seat.WHITE.toEngine(it) }.toSet())
        assertEquals(BLACK_HOME.toSet(), userHome.map { Seat.BLACK.toEngine(it) }.toSet())
    }

    @Test
    fun testUserSquareNames() {
        assertEquals("a1", Seat.WHITE.userSquareName(0))
        assertEquals("h8", Seat.WHITE.userSquareName(63))
        assertEquals("h8", Seat.BLACK.userSquareName(0))
        assertEquals("a1", Seat.BLACK.userSquareName(63))
    }

    @Test
    fun testMoveNotationUsesUserFrame() {
        assertEquals("a1 → a2", Move(0, 8).toUserNotation(Seat.WHITE))
        assertEquals("h8 → h7", Move(0, 8).toUserNotation(Seat.BLACK))
    }

    @Test
    fun testUserRowsAndColumnsAreOneBased() {
        assertEquals(1, Seat.WHITE.userRow(0))
        assertEquals(1, Seat.WHITE.userCol(0))
        assertEquals(8, Seat.WHITE.userRow(56))
        assertEquals(8, Seat.WHITE.userCol(7))
        assertTrue(Seat.BLACK.userRow(0) == 8)
    }
}
