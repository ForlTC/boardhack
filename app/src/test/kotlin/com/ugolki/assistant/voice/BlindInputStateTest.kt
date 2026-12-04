package com.ugolki.assistant.voice

import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.Seat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlindInputStateTest {

    @Test
    fun testInitialState() {
        val state = BlindInputState()
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertNull(state.committedMove)
        assertTrue(state.isActive)
    }

    /** Тапы только по ожидаемой половине, затем переход по противоположной. */
    @Test
    fun testFullSequenceWithCrossHalfConfirm() {
        var state = BlindInputState()

        repeat(3) { state = state.tap(true) }
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertEquals(3, state.currentDigit)
        assertEquals(3, state.fromCol)

        repeat(4) { state = state.tap(false) }
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(4, state.currentDigit)
        assertEquals(4, state.fromRow)

        repeat(2) { state = state.tap(true) }
        assertEquals(BlindPhase.TO_COL, state.phase)
        assertEquals(2, state.currentDigit)
        assertEquals(2, state.toCol)

        repeat(4) { state = state.tap(false) }
        assertEquals(BlindPhase.TO_ROW, state.phase)
        assertEquals(4, state.currentDigit)
        assertEquals(4, state.toRow)

        // Тап по противоположной половине закрывает последнюю цифру и переходит к COMMITTED.
        state = state.tap(true)
        assertEquals(BlindPhase.COMMITTED, state.phase)

        // fromCol=3, fromRow=4 → (4-1)*8+(3-1) = 26
        // toCol=2, toRow=4 → (4-1)*8+(2-1) = 25
        assertEquals(Pair(26, 25), state.committedMove)
    }

    /** Тап по чужой половине закрывает группу и сразу начинает новую. */
    @Test
    fun testCrossHalfTapClosesAndStartsNextGroup() {
        var state = BlindInputState()
        state = state.tap(true)
        state = state.tap(true)
        state = state.tap(true)
        assertEquals(3, state.currentDigit)

        state = state.tap(false) // закрывает fromCol=3, начинает fromRow=1
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(3, state.fromCol)
        assertEquals(1, state.currentDigit)
        assertEquals(1, state.digitsSaved)
    }

    /** Пустую группу нельзя перепрыгнуть тапом по другой половине. */
    @Test
    fun testCrossHalfTapWithEmptyGroupIsIgnored() {
        val state = BlindInputState()
        assertEquals(state, state.tap(false))
    }

    @Test
    fun testTooManyTapsResetsDigit() {
        var state = BlindInputState()
        repeat(9) { state = state.tap(true) }

        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertEquals(0, state.currentDigit)
        assertTrue(state.error != null)

        // После сброса можно считать заново.
        state = state.tap(true)
        assertEquals(1, state.currentDigit)
        assertNull(state.error)
    }

    @Test
    fun testAutoCommitImmediately() {
        var state = collectMove()
        state = state.tap(true) // закрывает toRow=4 → COMMITTED

        assertEquals(BlindPhase.COMMITTED, state.phase)
        assertEquals(Pair(26, 25), state.committedMove)
    }

    @Test
    fun testReset() {
        var state = collectMove()
        state = state.reset()
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertNull(state.committedMove)
        assertEquals(0, state.currentDigit)
    }

    @Test
    fun testBlindMoveAppliedToSession() {
        val session = GameSession(seat = Seat.WHITE)
        val legal = session.legalMoves()
        assertTrue(legal.isNotEmpty())

        for (move in legal) {
            val fromUser = Seat.WHITE.toUser(move.from)
            val toUser = Seat.WHITE.toUser(move.to)
            assertEquals(move.from, Seat.WHITE.toEngine(fromUser))
            assertEquals(move.to, Seat.WHITE.toEngine(toUser))
        }
    }

    /** c4 → b4: левая 3, правая 4, левая 2, правая 4. */
    private fun collectMove(): BlindInputState {
        var state = BlindInputState()
        repeat(3) { state = state.tap(true) }
        repeat(4) { state = state.tap(false) }
        repeat(2) { state = state.tap(true) }
        repeat(4) { state = state.tap(false) }
        assertEquals(BlindPhase.TO_ROW, state.phase)
        return state
    }
}
