package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraughtsPositionDraftTest {

    private fun draftWith(vararg pieces: Pair<Int, PieceView>) = DraughtsPositionDraft(
        cells = MutableList<PieceView?>(64) { null }.also { cells ->
            pieces.forEach { (sq, piece) -> cells[sq] = piece }
        },
    )

    @Test
    fun testEmptyFen() {
        assertEquals("W:W:B", DraughtsPositionDraft().toFen())
    }

    @Test
    fun testStandardInitialFen() {
        val cells = MutableList<PieceView?>(64) { null }
        DRAUGHTS_8X8_SQUARE_NAMES.take(12).forEach { name ->
            cells[draughtsEngineSquare(name)] = PieceView(PieceType.MAN, BLACK)
        }
        DRAUGHTS_8X8_SQUARE_NAMES.takeLast(12).forEach { name ->
            cells[draughtsEngineSquare(name)] = PieceView(PieceType.MAN, WHITE)
        }
        val draft = DraughtsPositionDraft(cells = cells)
        assertEquals(
            "W:W21,22,23,24,25,26,27,28,29,30,31,32:" +
                "B1,2,3,4,5,6,7,8,9,10,11,12",
            draft.toFen(),
        )
        assertNull(draft.validationError())
    }

    @Test
    fun testOnlyDarkSquaresArePlaced() {
        val draft = DraughtsPositionDraft()
        // a1 (0) — тёмная, b1 (1) — светлая.
        val onDark = draft.place(0)
        assertEquals(PieceView(PieceType.MAN, WHITE), onDark.cells[0])
        val onLight = draft.place(1)
        assertEquals(draft, onLight)
    }

    @Test
    fun testKingsArePrefixed() {
        val draft = draftWith(
            draughtsEngineSquare("b2") to PieceView(PieceType.DAMKA, WHITE),
            draughtsEngineSquare("b8") to PieceView(PieceType.MAN, BLACK),
        )
        // b2 — индекс 24 (номер 25), b8 — индекс 0 (номер 1).
        assertEquals("W:WK25:B1", draft.toFen())
    }

    @Test
    fun testValidationRequiresBothSides() {
        assertNotNull(DraughtsPositionDraft().validationError())
        val onlyWhite = draftWith(0 to PieceView(PieceType.MAN, WHITE))
        assertNotNull(onlyWhite.validationError())
    }

    @Test
    fun testValidationRejectsManOnLastRank() {
        val draft = draftWith(
            draughtsEngineSquare("b2") to PieceView(PieceType.MAN, WHITE),
            draughtsEngineSquare("d8") to PieceView(PieceType.MAN, BLACK),
            // Чёрная шашка на первой линии должна быть дамкой.
            draughtsEngineSquare("a1") to PieceView(PieceType.MAN, BLACK),
        )
        assertNotNull(draft.validationError())
    }

    @Test
    fun testSquareNamesMatchPythonOrder() {
        assertEquals(32, DRAUGHTS_8X8_SQUARE_NAMES.size)
        assertEquals("b8", DRAUGHTS_8X8_SQUARE_NAMES.first())
        assertEquals("g1", DRAUGHTS_8X8_SQUARE_NAMES.last())
        assertEquals(57, draughtsEngineSquare("b8"))
        assertEquals(0, draughtsEngineSquare("a1"))
        assertTrue(DraughtsPositionDraft().isDark(0))
    }

    @Test
    fun testSerializeRestoresAllFields() {
        val draft = draftWith(
            draughtsEngineSquare("b2") to PieceView(PieceType.DAMKA, WHITE),
            draughtsEngineSquare("d8") to PieceView(PieceType.MAN, BLACK),
        ).copy(
            placing = PieceView(PieceType.DAMKA, BLACK),
            userSide = BLACK,
            sideToMove = BLACK,
            variant = "brazilian",
            mirrorEnabled = true,
        )

        assertEquals(draft, DraughtsPositionDraft.deserialize(draft.serialize()))
    }

    @Test
    fun testOldDraftFormatKeepsDefaults() {
        val draft = draftWith(
            draughtsEngineSquare("b2") to PieceView(PieceType.MAN, WHITE),
        )
        // Старый формат: клетки|сторона|первый ход|вариант|зеркало.
        val legacy = draft.serialize().split("|").take(5).joinToString("|")
        val restored = DraughtsPositionDraft.deserialize(legacy)

        assertEquals(PieceView(PieceType.MAN, WHITE), restored.placing)
        assertEquals(draft.cells, restored.cells)
    }

    @Test
    fun testMirrorStaysOnDarkSquareAndShiftsColumn() {
        val draft = DraughtsPositionDraft()
        val c3 = draughtsEngineSquare("c3")
        val mirrored = draft.verticalMirror(c3)

        // c3 → d6: отражение по горизонтали плюс сдвиг на столбец.
        assertEquals(draughtsEngineSquare("d6"), mirrored)
        assertTrue(draft.isDark(c3))
        assertTrue(draft.isDark(mirrored))
    }

    @Test
    fun testMirrorIsInvolution() {
        val draft = DraughtsPositionDraft()
        for (sq in 0 until 64) {
            assertEquals(sq, draft.verticalMirror(draft.verticalMirror(sq)))
        }
    }

    @Test
    fun testPlaceMirrorsPieceOntoDarkSquare() {
        val draft = DraughtsPositionDraft()
            .setMirrorEnabled(true)
            .place(draughtsEngineSquare("c3"))

        assertEquals(
            PieceView(PieceType.MAN, WHITE),
            draft.cells[draughtsEngineSquare("c3")],
        )
        // Зеркальная шашка — на d6, а не «ровно над» на c6 (светлая клетка).
        assertEquals(
            PieceView(PieceType.MAN, BLACK),
            draft.cells[draughtsEngineSquare("d6")],
        )
        assertNull(draft.cells[draughtsEngineSquare("c6")])
    }

    @Test
    fun testMirrorForBlackSeatUsesBlackFrame() {
        val draft = DraughtsPositionDraft(userSide = BLACK)
            .setMirrorEnabled(true)
            .place(0) // левый нижний угол рамки чёрных

        // Пользовательская a1 для чёрных — это h8 движка, зеркало — g1.
        assertEquals(
            PieceView(PieceType.MAN, WHITE),
            draft.cells[draughtsEngineSquare("h8")],
        )
        assertEquals(
            PieceView(PieceType.MAN, BLACK),
            draft.cells[draughtsEngineSquare("g1")],
        )
        assertTrue(draft.isDark(draughtsEngineSquare("g1")))
    }
}
