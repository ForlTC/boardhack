package com.ugolki.assistant.game

import com.github.bhlangonijr.chesslib.Board
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessPositionDraftTest {

    private fun draftWith(vararg pieces: Pair<Int, PieceView>) = ChessPositionDraft(
        cells = MutableList<PieceView?>(64) { null }.also { cells ->
            pieces.forEach { (sq, piece) -> cells[sq] = piece }
        },
    )

    @Test
    fun testEmptyBoardFen() {
        assertEquals(
            "8/8/8/8/8/8/8/8 w - - 0 1",
            ChessPositionDraft().toFen(),
        )
    }

    @Test
    fun testSimplePositionFen() {
        val draft = draftWith(
            4 to PieceView(PieceType.KING, WHITE),   // e1
            60 to PieceView(PieceType.KING, BLACK),  // e8
            12 to PieceView(PieceType.PAWN, WHITE),  // e2
        )
        assertEquals(
            "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1",
            draft.toFen(),
        )
        assertNull(draft.validationError())
    }

    @Test
    fun testCastlingFlagsOnlyWhenPiecesInPlace() {
        val draft = draftWith(
            4 to PieceView(PieceType.KING, WHITE),  // e1
            0 to PieceView(PieceType.ROOK, WHITE),  // a1
        ).copy(
            whiteKingSide = false,
            whiteQueenSide = true,
            blackKingSide = false,
            blackQueenSide = false,
        )
        assertEquals("8/8/8/8/8/8/8/R3K3 w Q - 0 1", draft.toFen())

        // Флаг включён, но ладьи на месте нет — право не попадает в FEN.
        val noRook = draft.copy(whiteQueenSide = true, cells = draft.cells.toMutableList().also {
            it[0] = null
        })
        assertEquals("8/8/8/8/8/8/8/4K3 w - - 0 1", noRook.toFen())
    }

    @Test
    fun testPlacementUsesUserSeat() {
        val draft = ChessPositionDraft(
            placing = PieceView(PieceType.PAWN, WHITE),
            userSide = BLACK,
        )
        // Пользовательская a1 при игре чёрными — это h8 движка (63).
        val next = draft.place(0)
        assertEquals(PieceView(PieceType.PAWN, WHITE), next.cells[63])
        // Повторный тап убирает фигуру.
        assertNull(next.place(0).cells[63])
    }

    @Test
    fun testBlackSeatKeepsBoardUpright() {
        val seat = ChessPositionDraft(userSide = BLACK).seat
        assertEquals(Seat.BLACK, seat)
        // Рамка чёрных, но без дополнительного физического переворота:
        // редактор и партия используют одну и ту же ориентацию.
        assertFalse(seat.flipped)
    }

    @Test
    fun testValidationRequiresBothKings() {
        assertNotNull(ChessPositionDraft().validationError())
        val onlyWhite = draftWith(4 to PieceView(PieceType.KING, WHITE))
        assertNotNull(onlyWhite.validationError())
    }

    @Test
    fun testValidationRejectsPawnOnBackRank() {
        val draft = draftWith(
            0 to PieceView(PieceType.KING, WHITE),
            63 to PieceView(PieceType.KING, BLACK),
            1 to PieceView(PieceType.PAWN, WHITE), // b1
        )
        assertNotNull(draft.validationError())
    }

    @Test
    fun testValidationRejectsOpponentInCheck() {
        val draft = draftWith(
            0 to PieceView(PieceType.KING, WHITE),   // a1
            60 to PieceView(PieceType.KING, BLACK),  // e8
            4 to PieceView(PieceType.ROOK, WHITE),   // e1 — шах чёрным
        )
        assertNotNull(draft.validationError())
    }

    @Test
    fun testFenAcceptedByChesslib() {
        val draft = draftWith(
            4 to PieceView(PieceType.KING, WHITE),
            60 to PieceView(PieceType.KING, BLACK),
        )
        // Не должно бросить: FEN структурно валиден для chesslib.
        Board().loadFromFen(draft.toFen())
    }

    @Test
    fun testSerializeRestoresAllFields() {
        val draft = draftWith(
            4 to PieceView(PieceType.KING, WHITE),
            60 to PieceView(PieceType.KING, BLACK),
        ).copy(
            placing = PieceView(PieceType.KNIGHT, BLACK),
            userSide = BLACK,
            sideToMove = BLACK,
            whiteKingSide = false,
            whiteQueenSide = true,
            blackKingSide = true,
            blackQueenSide = false,
            mirrorEnabled = true,
        )

        assertEquals(draft, ChessPositionDraft.deserialize(draft.serialize()))
    }

    @Test
    fun testOldDraftFormatKeepsDefaults() {
        val draft = draftWith(4 to PieceView(PieceType.KING, WHITE))
        // Старый формат: клетки|сторона|зеркало — без первого хода,
        // рокировок и выбранной фигуры.
        val legacy = draft.serialize().split("|").take(3).joinToString("|")
        val restored = ChessPositionDraft.deserialize(legacy)

        assertEquals(WHITE, restored.sideToMove)
        assertTrue(restored.whiteKingSide)
        assertTrue(restored.whiteQueenSide)
        assertTrue(restored.blackKingSide)
        assertTrue(restored.blackQueenSide)
        assertEquals(PieceView(PieceType.PAWN, WHITE), restored.placing)
    }
}
