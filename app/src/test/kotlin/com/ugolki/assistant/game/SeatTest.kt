package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK_HOME
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.WHITE_HOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeatTest {

    @Test
    fun testTransformsAreInvolutionsForAllSquares() {
        for (seat in Seat.all) {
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
        assertEquals("a1 - a2", Move(0, 8).toUserNotation(Seat.WHITE))
        assertEquals("h8 - h7", Move(0, 8).toUserNotation(Seat.BLACK))
    }

    @Test
    fun testUserRowsAndColumnsAreOneBased() {
        assertEquals(1, Seat.WHITE.userRow(0))
        assertEquals(1, Seat.WHITE.userCol(0))
        assertEquals(8, Seat.WHITE.userRow(56))
        assertEquals(8, Seat.WHITE.userCol(7))
        assertTrue(Seat.BLACK.userRow(0) == 8)
    }

    @Test
    fun testFlippedWhiteMapsA1NameToOpponentCorner() {
        val seat = Seat.WHITE_FLIPPED
        // Перевёрнутая рамка: «a1» — правый верхний угол экрана,
        // физически это h8 (дом соперника); «h8» — нижний левый (мой дом).
        assertEquals(63, seat.toEngine(0))
        assertEquals(0, seat.toEngine(63))
        assertEquals("a1", seat.userSquareName(63))
        assertEquals("h8", seat.userSquareName(0))
    }

    @Test
    fun testFlippedBlackMapsA1NameToUserCorner() {
        val seat = Seat.BLACK_FLIPPED
        // Для чёрных каноническая рамка уже зеркальна, поэтому двойной
        // поворот возвращает тождество: «a1» — их дом, физически a1.
        assertEquals(0, seat.toEngine(0))
        assertEquals(63, seat.toEngine(63))
        assertEquals("a1", seat.userSquareName(0))
        assertEquals("h8", seat.userSquareName(63))
    }

    @Test
    fun testFlippedKeepsWhitePiecesAtBottom() {
        // Доска не переворачивается: домашние клетки белых (нижние ряды)
        // остаются в нижних визуальных рядах при перевёрнутой рамке.
        val seat = Seat.WHITE_FLIPPED
        for (visualRow in 5..7) {
            for (visualCol in 0..7) {
                val engineSq = seat.toEngine(seat.userSqAt(visualRow, visualCol))
                assertTrue("ряд $visualRow: клетка $engineSq", engineSq in 0..23)
            }
        }
    }

    @Test
    fun testFlippedLabels() {
        val seat = Seat.WHITE_FLIPPED
        assertTrue(seat.labelsFlipped)
        // Буквы сверху: h слева … a справа; цифры справа: 1 сверху, 8 снизу.
        assertEquals('h', seat.fileLabel(0))
        assertEquals('a', seat.fileLabel(7))
        assertEquals(1, seat.rankLabel(0))
        assertEquals(8, seat.rankLabel(7))
        // Верхний правый угол — a1, нижний левый — h8.
        assertEquals(0, seat.userSqAt(0, 7))
        assertEquals(63, seat.userSqAt(7, 0))
        // Обычная рамка — подписи как раньше.
        assertFalse(Seat.WHITE.labelsFlipped)
        assertEquals('a', Seat.WHITE.fileLabel(0))
        assertEquals(8, Seat.WHITE.rankLabel(0))
    }
}
