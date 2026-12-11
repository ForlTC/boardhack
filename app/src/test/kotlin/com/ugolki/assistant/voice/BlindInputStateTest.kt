package com.ugolki.assistant.voice

import com.ugolki.assistant.games.core.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Слепой ввод с кнопками: половина ждёт ввода — выбираем кнопку, тап по
 * подтверждённой половине (или «Подтвердить») закрепляет выбор.
 */
class BlindInputStateTest {

    @Test
    fun testInitialState() {
        val state = BlindInputState()
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertTrue(state.expectsLeft)
        assertTrue(state.sideActive(isLeft = true))
        assertTrue(state.sideActive(isLeft = false).not())
        assertNull(state.committedMove)
        assertTrue(state.isActive)
    }

    /** Выбор кнопками и подтверждение тапом по другой половине. */
    @Test
    fun testFullMoveWithButtonSelection() {
        var state = BlindInputState()

        // Буква «откуда»: d = 4.
        state = state.select(4)
        assertEquals(4, state.fromCol)
        assertEquals(4, state.currentDigit)
        // Можно передумать и нажать другую кнопку.
        state = state.select(3)
        assertEquals(3, state.fromCol)
        assertEquals(BlindPhase.FROM_COL, state.phase)

        // Подтверждение: тап по правой половине.
        state = state.confirmDigit()
        assertEquals(3, state.fromCol)
        assertEquals(BlindPhase.FROM_ROW, state.phase)
        assertTrue(state.expectsLeft.not())
        assertEquals(0, state.currentDigit)
        assertEquals(1, state.digitsSaved)

        // Цифра «откуда»: 4.
        state = state.select(4).confirmDigit()
        assertEquals(4, state.fromRow)
        assertEquals(BlindPhase.TO_COL, state.phase)

        // Буква «куда»: b = 2.
        state = state.select(2).confirmDigit()
        assertEquals(2, state.toCol)
        assertEquals(BlindPhase.TO_ROW, state.phase)

        // Цифра «куда»: 4 — ход собран.
        state = state.select(4).confirmDigit()
        assertEquals(BlindPhase.COMMITTED, state.phase)
        // c4 → b4: (4-1)*8+(3-1) = 26, (4-1)*8+(2-1) = 25.
        assertEquals(Pair(26, 25), state.committedMove)
        assertEquals(4, state.digitsSaved)
    }

    /** Пустую группу подтвердить нельзя. */
    @Test
    fun testEmptyGroupCannotBeConfirmed() {
        val state = BlindInputState().confirmDigit()
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertEquals(0, state.currentDigit)
        assertEquals(0, state.digitsSaved)
    }

    /** Кнопка «Подтвердить» работает на любой активной половине. */
    @Test
    fun testConfirmButtonMovesToNextGroup() {
        val state = BlindInputState().select(1).confirmDigit()
        assertEquals(1, state.fromCol)
        assertEquals(BlindPhase.FROM_ROW, state.phase)
    }

    /** Значение вне 1..8 игнорируется. */
    @Test
    fun testOutOfRangeValueIgnored() {
        val state = BlindInputState()
        assertEquals(state, state.select(0))
        assertEquals(state, state.select(9))
    }

    /** После COMMITTED ввод заморожен. */
    @Test
    fun testCommittedIsFrozen() {
        val done = collectMove().confirmDigit()
        assertEquals(BlindPhase.COMMITTED, done.phase)
        assertEquals(done, done.select(2))
        assertEquals(done, done.confirmDigit())
    }

    @Test
    fun testPromotionChoiceAndDefaults() {
        val options = listOf(
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
        )
        val committed = collectMove().confirmDigit()
        assertEquals(BlindPhase.COMMITTED, committed.phase)

        val byDefault = committed.enterPromotion(options)
        assertEquals(BlindPhase.PROMOTION, byDefault.phase)
        assertEquals(PieceType.QUEEN, byDefault.selectedPromotion)
        assertEquals(1, byDefault.currentDigit)
        assertTrue(byDefault.sideActive(isLeft = true))
        assertTrue(byDefault.sideActive(isLeft = false).not())
        assertEquals(4, byDefault.valueOnSide(isLeft = false))
        assertEquals(
            PieceType.QUEEN,
            byDefault.confirmDigit().selectedPromotion,
        )

        val chosen = byDefault.select(4)
        assertEquals(PieceType.KNIGHT, chosen.selectedPromotion)
        assertEquals(4, chosen.currentDigit)
        val done = chosen.confirmDigit()
        assertEquals(BlindPhase.COMMITTED, done.phase)
        assertEquals(PieceType.KNIGHT, done.selectedPromotion)
        assertEquals(Pair(26, 25), done.committedMove)
    }

    @Test
    fun testReset() {
        var state = collectMove()
        state = state.reset()
        assertEquals(BlindPhase.FROM_COL, state.phase)
        assertNull(state.committedMove)
        assertEquals(0, state.currentDigit)
        assertNull(state.error)
    }

    /** Кто на какой половине активен и что показывают подтверждённые. */
    @Test
    fun testSideState() {
        var state = BlindInputState()
        // FROM_COL: левая активна, правая ничего не показывает.
        assertTrue(state.sideActive(isLeft = true))
        assertTrue(state.sideActive(isLeft = false).not())
        assertNull(state.valueOnSide(isLeft = false))

        state = state.select(3).confirmDigit()
        // FROM_ROW: правая активна, левая показывает «c».
        assertTrue(state.sideActive(isLeft = true).not())
        assertTrue(state.sideActive(isLeft = false))
        assertEquals(3, state.valueOnSide(isLeft = true))

        state = state.select(4).confirmDigit()
        // TO_COL: левая активна, правая показывает цифру «откуда».
        assertTrue(state.sideActive(isLeft = true))
        assertTrue(state.sideActive(isLeft = false).not())
        assertEquals(4, state.valueOnSide(isLeft = false))
    }

    /** c4 → b4: левая 3, правая 4, левая 2, правая 4. */
    private fun collectMove(): BlindInputState =
        BlindInputState()
            .select(3).confirmDigit()
            .select(4).confirmDigit()
            .select(2).confirmDigit()
            .select(4)
}