package com.ugolki.assistant.game

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {

    @Test
    fun testInitialPosition() {
        val session = GameSession(seat = Seat.WHITE)

        assertEquals(0, session.plyCount)
        assertEquals(WHITE, session.sideToMove)
        assertEquals(12, session.legalMoves().size)
        assertEquals(ONGOING, session.status())
        assertTrue(session.moves.isEmpty())
        assertTrue(session.isUserTurn)
    }

    @Test
    fun testEveryOpeningMoveAppliesAndAlternatesSide() {
        val opening = GameSession(seat = Seat.WHITE).legalMoves()

        for (move in opening) {
            val session = GameSession(seat = Seat.WHITE)
            val result = session.apply(move)

            assertTrue("move ${move.toNotation()} rejected: $result", result is ApplyResult.Applied)
            assertEquals(1, session.plyCount)
            assertEquals(BLACK, session.sideToMove)
            assertEquals(move.from, session.lastMove?.from)
            assertEquals(move.to, session.lastMove?.to)
            assertEquals(ONGOING, session.status())
        }
    }

    @Test
    fun testRejectsPieceOfOtherSide() {
        val session = GameSession(seat = Seat.WHITE)
        // f6 — шашка чёрных, сейчас ход белых.
        assertEquals(ApplyResult.NotYourPiece, session.apply(Move(45, 46)))
    }

    @Test
    fun testRejectsIllegalMove() {
        val session = GameSession(seat = Seat.WHITE)
        // a2 занята своей шашкой.
        assertEquals(ApplyResult.Illegal, session.apply(Move(0, 8)))
    }

    @Test
    fun testResolveUserMoveForBlackSeat() {
        val session = GameSession(seat = Seat.BLACK)
        val move = session.legalMoves().first()

        val result = session.resolveUserMove(
            fromUser = Seat.BLACK.toUser(move.from),
            toUser = Seat.BLACK.toUser(move.to),
        )

        assertTrue(result is ApplyResult.Applied)
        assertEquals(move.from, session.lastMove?.from)
        assertEquals(move.to, session.lastMove?.to)
        assertEquals(BLACK, session.sideToMove)
        assertTrue(session.isUserTurn)
    }

    @Test
    fun testUndoRestoresPosition() {
        val session = GameSession(seat = Seat.WHITE)
        val initial = session.snapshot().cells
        val move = session.legalMoves().first()

        session.apply(move)
        assertTrue(session.undo())

        assertEquals(initial, session.snapshot().cells)
        assertEquals(0, session.plyCount)
        assertEquals(WHITE, session.sideToMove)
        assertTrue(session.moves.isEmpty())
    }

    @Test
    fun testUndoWithoutMovesDoesNothing() {
        val session = GameSession(seat = Seat.WHITE)
        assertTrue(!session.undo())
        assertEquals(0, session.plyCount)
    }

    @Test
    fun testNoLegalMovesIsLoss() {
        val session = GameSession(
            seat = Seat.WHITE,
            initialBoard = Board.empty(),
        )

        assertEquals(0, session.legalMoves().size)
        assertEquals(BLACK_WINS, session.status())
        assertEquals(BLACK_WINS, session.snapshot().status)
        assertEquals(ApplyResult.GameOver, session.apply(Move(0, 1)))
    }

    @Test
    fun testNoPlyLimitsSessionContinues() {
        // Лимиты ходов убраны: на 80-м полуходе партия не заканчивается,
        // ходы легальны, статус — ONGOING до полного доведения шашек.
        val session = GameSession(
            seat = Seat.WHITE,
            initialBoard = Board.initial(),
            initialPlyCount = 80,
        )

        assertEquals(ONGOING, session.status())
        assertTrue(session.legalMoves().isNotEmpty())
        assertEquals(
            ApplyResult.Applied::class,
            session.apply(session.legalMoves().first())::class,
        )
    }

    @Test
    fun testSnapshotIsDetached() {
        val session = GameSession(seat = Seat.WHITE)
        val snapshot = session.snapshot()
        val copy = snapshot.cells.toMutableList()
        copy[0] = 999

        assertEquals(1, session.snapshot().cells[0])
    }
}
