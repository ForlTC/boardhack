package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionDraftTest {

    @Test
    fun testEmptyDraftHasNoColorOrTargets() {
        val draft = PositionDraft()

        assertNull(draft.userPiece)
        assertNull(draft.userSeat)
        assertFalse(draft.hasUserPieces)
        assertTrue(draft.userTargetCells.isEmpty())
        assertFalse(draft.canStart())
    }

    @Test
    fun testFirstPieceInUserHalfSetsWhiteColor() {
        var draft = PositionDraft()
        draft = draft.toggleSquare(0) // a1

        assertEquals(WHITE_MAN, draft.userPiece)
        assertEquals(Seat.WHITE, draft.userSeat)
        assertEquals(setOf(0), draft.userCells())
        assertEquals(setOf(63), draft.userTargetCells)
        assertNull(draft.opponentPiece)
        assertFalse(draft.canStart())
    }

    @Test
    fun testBlackPieceInUserHalfMakesUserBlack() {
        var draft = PositionDraft()
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(0)

        assertEquals(BLACK_MAN, draft.userPiece)
        assertEquals(Seat.BLACK, draft.userSeat)
        assertEquals(setOf(63), draft.userTargetCells)
    }

    @Test
    fun testOpponentColorOnlyInOpponentHalf() {
        var draft = PositionDraft()
        draft = draft.toggleSquare(0) // белые пользователя

        // Белая шашка в верхнюю половину не ставится.
        draft = draft.toggleSquare(56)
        assertEquals(EMPTY, draft.cells[56])

        // Чёрная — ставится.
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(56)
        assertEquals(BLACK_MAN, draft.cells[56])
        assertEquals(BLACK_MAN, draft.opponentPiece)
        assertTrue(draft.canStart())
    }

    @Test
    fun testUserColorOnlyInUserHalf() {
        var draft = PositionDraft()
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(0) // пользователь играет чёрными

        draft = draft.setPlacingPiece(WHITE_MAN)
        draft = draft.toggleSquare(8) // белая в нижнюю половину — нельзя
        assertEquals(EMPTY, draft.cells[8])

        draft = draft.toggleSquare(56) // белая в верхнюю — можно
        assertEquals(WHITE_MAN, draft.cells[56])
    }

    @Test
    fun testMirrorModeCreatesAndRemovesOpponent() {
        var draft = PositionDraft().setMirrorEnabled(true)
        draft = draft.toggleSquare(0)
        draft = draft.toggleSquare(2)

        assertEquals(WHITE_MAN, draft.cells[0])
        assertEquals(WHITE_MAN, draft.cells[2])
        assertEquals(BLACK_MAN, draft.cells[63])
        assertEquals(BLACK_MAN, draft.cells[61])
        assertEquals(setOf(63, 61), draft.userTargetCells)

        draft = draft.toggleSquare(0)

        assertEquals(EMPTY, draft.cells[0])
        assertEquals(EMPTY, draft.cells[63])
        assertEquals(WHITE_MAN, draft.cells[2])
        assertEquals(BLACK_MAN, draft.cells[61])
    }

    @Test
    fun testMirrorModeForbidsOpponentEditing() {
        var draft = PositionDraft().setMirrorEnabled(true)
        draft = draft.toggleSquare(0)

        val afterSelectingOpponent = draft.setPlacingPiece(BLACK_MAN)
        assertEquals(draft, afterSelectingOpponent)

        val afterUpperTap = draft.toggleSquare(56)
        assertEquals(draft, afterUpperTap)
    }

    @Test
    fun testEnablingMirrorSynchronizesExistingOpponent() {
        var draft = PositionDraft()
        draft = draft.toggleSquare(0)
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(50)

        draft = draft.setMirrorEnabled(true)

        assertEquals(EMPTY, draft.cells[50])
        assertEquals(BLACK_MAN, draft.cells[63])
        assertEquals(WHITE_MAN, draft.cells[0])
    }

    @Test
    fun testEnablingMirrorWithoutUserPiecesClearsOpponent() {
        var draft = PositionDraft()
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(56)

        draft = draft.setMirrorEnabled(true)

        assertTrue(draft.cells.all { it == EMPTY })
        assertTrue(draft.mirrorEnabled)
    }

    @Test
    fun testDisablingMirrorKeepsOpponentAndAllowsIndependentEditing() {
        var draft = PositionDraft().setMirrorEnabled(true)
        draft = draft.toggleSquare(0)

        draft = draft.setMirrorEnabled(false)
        assertEquals(BLACK_MAN, draft.cells[63])

        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(50)

        assertEquals(BLACK_MAN, draft.cells[50])
        assertEquals(setOf(63), draft.userTargetCells)
    }

    @Test
    fun testTargetDoesNotFollowOpponentWhenMirrorIsOff() {
        var draft = PositionDraft()
        draft = draft.toggleSquare(0)
        draft = draft.toggleSquare(2)
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(48)
        draft = draft.toggleSquare(50)

        assertEquals(setOf(63, 61), draft.userTargetCells)
        assertNotEquals(draft.opponentCells(), draft.userTargetCells)
    }

    @Test
    fun testUnequalCountsBecomeCustomRules() {
        var draft = PositionDraft()
        draft = draft.toggleSquare(0)
        draft = draft.toggleSquare(1)
        draft = draft.toggleSquare(2)
        draft = draft.setPlacingPiece(BLACK_MAN)
        for (sq in 56..60) {
            draft = draft.toggleSquare(sq)
        }

        assertTrue(draft.canStart())
        val rules = draft.toRules(Seat.WHITE)

        assertEquals(3, rules.menCount(WHITE))
        assertEquals(5, rules.menCount(BLACK))
        assertEquals(setOf(63, 62, 61), rules.target(WHITE).toSet())
        assertEquals(setOf(7, 6, 5, 4, 3), rules.target(BLACK).toSet())
        assertEquals(3, draft.toBoard(Seat.WHITE).countMan(WHITE_MAN))
        assertEquals(5, draft.toBoard(Seat.WHITE).countMan(BLACK_MAN))
    }

    @Test
    fun testBlackSeatConversionToCanonicalBoard() {
        var draft = PositionDraft()
        draft = draft.setPlacingPiece(BLACK_MAN)
        draft = draft.toggleSquare(0) // чёрная в нижней половине пользователя
        draft = draft.setPlacingPiece(WHITE_MAN)
        draft = draft.toggleSquare(56) // белая в верхней половине

        val board = draft.toBoard(Seat.BLACK)
        assertEquals(BLACK_MAN, board.get(63))
        assertEquals(WHITE_MAN, board.get(7))

        val rules = draft.toRules(Seat.BLACK)
        assertEquals(setOf(63), rules.home(BLACK).toSet())
        assertEquals(setOf(0), rules.target(BLACK).toSet())
        assertEquals(setOf(7), rules.home(WHITE).toSet())
        assertEquals(setOf(56), rules.target(WHITE).toSet())
    }

    @Test
    fun testClearRemovesPiecesAndUserColor() {
        var draft = PositionDraft().setMirrorEnabled(true)
        draft = draft.toggleSquare(0)

        draft = draft.clearPieces()

        assertTrue(draft.cells.all { it == EMPTY })
        assertNull(draft.userPiece)
        assertNull(draft.userSeat)
        assertTrue(draft.mirrorEnabled)
        assertFalse(draft.canStart())
    }
}
