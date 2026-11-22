package com.ugolki.assistant.voice

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.WHITE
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
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertNull(state.committedMove)
        assertTrue(state.isActive)
    }

    @Test
    fun testFullSequenceLeftRightLeftRight() {
        // 3 тапа левая (строка 3), пауза, 4 тапа правая (столбец 4),
        // пауза, 2 тапа левая (строка 2), пауза, 4 тапа правая (столбец 4),
        // коммит → ход (3,4) → (2,4) в пользовательских координатах
        var state = BlindInputState()

        state = state.tap(true, 100)   // left, count=1
        state = state.tap(true, 300)   // left, count=2 (gap 200 < 450)
        state = state.tap(true, 600)   // left, count=3 (gap 300 < 450)
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(3, state.currentDigit)

        // Переход на правую halves: тап правой закрывает цифру 3 и начинает новую
        state = state.tap(false, 1100) // right, gap 500 (450-1200) → close fromRow=3, advance to FROM_COL
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertEquals(3, state.fromRow)
        assertEquals(1, state.currentDigit)

        state = state.tap(false, 1400) // right, count=2
        state = state.tap(false, 1700) // right, count=3
        state = state.tap(false, 2000) // right, count=4
        assertEquals(4, state.currentDigit)

        // Переход на левую: тап левой закрывает fromCol=4, advance to TO_ROW
        state = state.tap(true, 2600)  // left, gap 600 → close fromCol=4, advance
        assertEquals(BlindPhase.TO_ROW, state.phase)
        assertEquals(4, state.fromCol)
        assertEquals(1, state.currentDigit)

        state = state.tap(true, 2900)  // left, count=2
        assertEquals(2, state.currentDigit)

        // Переход на правую: тап правой закрывает toRow=2, advance to TO_COL
        state = state.tap(false, 3500) // right, gap 600 → close toRow=2, advance
        assertEquals(BlindPhase.TO_COL, state.phase)
        assertEquals(2, state.toRow)
        assertEquals(1, state.currentDigit)

        state = state.tap(false, 3800) // right, count=2
        state = state.tap(false, 4100) // right, count=3
        state = state.tap(false, 4400) // right, count=4
        assertEquals(4, state.currentDigit)

        // Коммит через тап на левую (закрывает toCol=4, advance to COMMITTED)
        state = state.tap(true, 5000) // left, gap 600 → close toCol=4, advance to COMMITTED
        assertEquals(BlindPhase.COMMITTED, state.phase)
        assertEquals(4, state.toCol)

        val move = state.committedMove
        assertEquals(Pair(19, 11), move) // (3-1)*8+(4-1)=19, (2-1)*8+(4-1)=11 → d3 → d2
    }

    @Test
    fun testCommitViaTimeout() {
        // Ввод 4 цифр, затем пауза > 1200 мс → авто-коммит
        var state = BlindInputState()
        state = state.tap(true, 100)   // left 1
        state = state.tap(false, 600)  // right → close fromRow=1, start fromCol=1
        state = state.tap(false, 900)  // right count=2
        state = state.tap(true, 1500)  // left → close fromCol=2, start toRow=1
        state = state.tap(true, 1800)  // left count=2
        state = state.tap(false, 2400) // right → close toRow=2, start toCol=1
        state = state.tap(false, 2700) // right count=2

        assertEquals(BlindPhase.TO_COL, state.phase)
        assertEquals(2, state.currentDigit)

        val committed = state.commit(5000) // gap > 1200 → commit
        assertEquals(BlindPhase.COMMITTED, committed.phase)
        // fromRow=1, fromCol=2 → user (1,2)=b1; toRow=2, toCol=2 → user (2,2)=b2
        assertEquals(Pair(1, 9), committed.committedMove)
    }

    @Test
    fun testTooManyTapsResetsDigit() {
        var state = BlindInputState()
        for (i in 1..9) {
            state = state.tap(true, 100L + i * 100)
        }
        // Девятый тап: цифра сброшена, но режим жив — можно считать заново.
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(0, state.currentDigit)
        assertTrue(state.error != null)

        // Сразу можно начать заново: следующий тап начинает новую цифру.
        state = state.tap(true, 1200)
        assertEquals(1, state.currentDigit)
        assertEquals(null, state.error)
    }

    @Test
    fun testClearHalf() {
        var state = BlindInputState()
        state = state.tap(true, 100)   // left count=1
        state = state.tap(true, 300)   // left count=2
        assertEquals(2, state.currentDigit)

        state = state.clearHalf(true) // clear left half (FROM_ROW expects left)
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(0, state.currentDigit)
        assertNull(state.fromRow)
    }

    @Test
    fun testClearWrongHalfIgnored() {
        var state = BlindInputState()
        state = state.tap(true, 100)   // left count=1
        val before = state
        state = state.clearHalf(false) // clear right half but we're on FROM_ROW (left)
        assertEquals(before, state) // ignored
    }

    @Test
    fun testReset() {
        var state = BlindInputState()
        state = state.tap(true, 100)
        state = state.tap(false, 600)
        state = state.reset()
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertNull(state.committedMove)
    }

    @Test
    fun testSameHalfAfterPauseRestartsDigit() {
        // 3 тапа, пауза > 450 мс, снова тапы на той же половине —
        // цифра перезапускается (исправление ошибки счёта).
        var state = BlindInputState()
        state = state.tap(true, 100)
        state = state.tap(true, 300)
        state = state.tap(true, 600)
        assertEquals(3, state.currentDigit)

        state = state.tap(true, 1300) // пауза 700 мс — цифра закрыта и перезапущена
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertEquals(1, state.currentDigit)

        state = state.tap(true, 1500)
        state = state.tap(true, 1700)
        assertEquals(3, state.currentDigit)
        // Предыдущая цифра была закрыта — счётчик принятых цифр вырос.
        assertEquals(1, state.digitsSaved)
    }

    @Test
    fun testClearHalfDuringNextPhaseClearsPressedHalf() {
        // Долгое нажатие на левую половину во время FROM_COL чистит строку «откуда».
        var state = BlindInputState()
        state = state.tap(true, 100)
        state = state.tap(true, 300)
        state = state.tap(true, 600)
        state = state.tap(false, 1300) // закрыли строку=3, столбец пошёл
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertEquals(3, state.fromRow)
        assertEquals(1, state.currentDigit)

        state = state.clearHalf(true)
        assertNull(state.fromRow)
        // Группа столбца не тронута.
        assertEquals(1, state.currentDigit)
    }

    @Test
    fun testBlindMoveAppliedToSession() {
        val session = GameSession(seat = Seat.WHITE)
        val legal = session.legalMoves()
        assertTrue(legal.isNotEmpty())

        // Проверяем обратное преобразование пользовательских координат
        // (используется при вводе хода в режиме слепого ввода и голосе)
        for (move in legal) {
            val fromUser = Seat.WHITE.toUser(move.from)
            val toUser = Seat.WHITE.toUser(move.to)
            assertEquals(move.from, Seat.WHITE.toEngine(fromUser))
            assertEquals(move.to, Seat.WHITE.toEngine(toUser))
        }
    }


}
