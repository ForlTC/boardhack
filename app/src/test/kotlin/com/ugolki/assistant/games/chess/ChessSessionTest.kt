package com.ugolki.assistant.games.chess

import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution
import com.github.bhlangonijr.chesslib.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessSessionTest {

    private fun newSession(seat: Seat = Seat.WHITE) = ChessSession(seat = seat)

    @Test
    fun testSquareOrderMatchesEngine() {
        // Каноническая нумерация движка: 0 = a1, 63 = h8; Square в chesslib
        // должен идти в том же порядке, иначе вся доска поедет.
        assertEquals(Square.A1, squareOf(0))
        assertEquals(Square.H1, squareOf(7))
        assertEquals(Square.A8, squareOf(56))
        assertEquals(Square.H8, squareOf(63))
    }

    @Test
    fun testInitialPosition() {
        val session = newSession()
        assertEquals(WHITE, session.sideToMove)
        assertEquals(0, session.plyCount)
        assertEquals(ONGOING, session.status)
        assertEquals(20, session.legalMoves().size)
        assertEquals(32, session.cells.count { it != null })
        assertNull(session.cornersRules)
    }

    @Test
    fun testApplyAndUndo() {
        val session = newSession()
        val applied = session.apply(UiMove(12, 28)) // e2-e4
        assertTrue(applied is SessionApplyResult.Applied)
        assertEquals(1, session.plyCount)
        assertEquals(com.ugolki.assistant.engine.BLACK, session.sideToMove)
        assertEquals(PieceType.PAWN, session.lastMove?.pieceType)
        assertNull(session.cells[12])
        assertEquals(PieceType.PAWN, session.cells[28]?.type)

        assertTrue(session.undo())
        assertEquals(0, session.plyCount)
        assertEquals(WHITE, session.sideToMove)
        assertEquals(PieceType.PAWN, session.cells[12]?.type)
        assertNull(session.cells[28])
    }

    @Test
    fun testWrongSideAndIllegal() {
        val session = newSession()
        // e7-e5 — чёрная пешка при ходе белых.
        assertTrue(session.apply(UiMove(52, 36)) is SessionApplyResult.NotYourPiece)
        // e2-e5 — пешка не ходит на три клетки.
        assertTrue(session.apply(UiMove(12, 36)) is SessionApplyResult.Illegal)
        assertEquals(0, session.plyCount)
    }

    @Test
    fun testFoolsMateIsBlackWin() {
        val session = newSession()
        // Классический дураковский мат: 1.f3 e5 2.g4 Qh4# — пешки d2 и e2
        // запирают королю отступление.
        listOf(
            13 to 21, // f2-f3
            52 to 36, // e7-e5
            14 to 30, // g2-g4
            59 to 31, // Qd8-h4
        ).forEach { (from, to) ->
            assertTrue("ход $from->$to", session.apply(UiMove(from, to)) is SessionApplyResult.Applied)
        }
        assertEquals(BLACK_WINS, session.status)
        assertEquals(4, session.plyCount)
    }

    @Test
    fun testStalemateIsDraw() {
        val session = ChessSession(seat = Seat.WHITE, startFen = "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(DRAW, session.status)
        assertTrue(session.legalMoves().isEmpty())
    }

    @Test
    fun testPromotionDefaultsToQueen() {
        val session = ChessSession(seat = Seat.WHITE, startFen = "8/P7/8/8/8/8/k6K/8 w - - 0 1")
        val applied = session.apply(UiMove(48, 56)) // a7-a8
        assertTrue(applied is SessionApplyResult.Applied)
        val move = (applied as SessionApplyResult.Applied).move
        assertEquals(PieceType.QUEEN, move.promotion)
        assertEquals(PieceType.QUEEN, session.cells[56]?.type)
    }

    @Test
    fun testPromotionChoiceRespected() {
        val session = ChessSession(seat = Seat.WHITE, startFen = "8/P7/8/8/8/8/k6K/8 w - - 0 1")
        val applied = session.apply(UiMove(48, 56, path = listOf(48, 56), promotion = PieceType.KNIGHT))
        assertTrue(applied is SessionApplyResult.Applied)
        assertEquals(PieceType.KNIGHT, (applied as SessionApplyResult.Applied).move.promotion)
        assertEquals(PieceType.KNIGHT, session.cells[56]?.type)
    }

    @Test
    fun testPromotionOptionsAndUserResolve() {
        val session = ChessSession(seat = Seat.WHITE, startFen = "8/P7/8/8/8/8/k6K/8 w - - 0 1")

        assertEquals(
            listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
            session.promotionOptions(48, 56),
        )
        assertTrue(session.promotionOptions(48, 40).isEmpty())

        val applied = session.resolveUserMove(48, 56, PieceType.KNIGHT) // a7-a8=конь
        assertTrue(applied is SessionApplyResult.Applied)
        assertEquals(PieceType.KNIGHT, (applied as SessionApplyResult.Applied).move.promotion)
        assertEquals(PieceType.KNIGHT, session.cells[56]?.type)
    }

    @Test
    fun testCastlingMovesAreLegal() {
        val session = ChessSession(
            seat = Seat.WHITE,
            startFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1",
        )
        val targets = session.legalMoves().filter { it.from == 4 }.map { it.to }.toSet()
        assertTrue(6 in targets) // O-O: e1-g1
        assertTrue(2 in targets) // O-O-O: e1-c1
    }

    @Test
    fun testSaveRestoreRoundTripWithPromotion() {
        val session = ChessSession(seat = Seat.WHITE, startFen = "8/P7/8/8/8/8/k6K/8 w - - 0 1")
        session.apply(UiMove(48, 56, path = listOf(48, 56), promotion = PieceType.KNIGHT))

        val saved = session.saveState()
        assertEquals(1, saved.moves.size)
        assertNotNull(saved.movesDetailed)
        assertTrue(saved.movesDetailed!!.contains("a7a8n"))

        val restored = ChessSession.restore(saved)
        assertNotNull(restored)
        assertEquals(session.plyCount, restored!!.plyCount)
        assertEquals(session.cells, restored.cells)
        assertEquals(PieceType.KNIGHT, restored.cells[56]?.type)
        assertEquals(session.moves, restored.moves)
    }

    @Test
    fun testRestoreRejectsCorruptHistory() {
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = CHESS_STANDARD_RULES_ID,
            startCells = null,
            moves = listOf(12 to 36), // e2-e5 — нелегально
            movesDetailed = "e2e5",
        )
        assertNull(ChessSession.restore(saved))
        // Партия без ходов теперь валидна: это позиция из редактора.
        val empty = ChessSession.restore(
            SavedGameState(false, false, CHESS_STANDARD_RULES_ID, null, emptyList()),
        )
        assertNotNull(empty)
        assertEquals(0, empty!!.plyCount)
    }

    @Test
    fun testVoiceKnightMove() {
        val session = newSession()
        val resolution = session.resolveVoiceInput(listOf("конь г1 ф3"))
        assertTrue(resolution is VoiceMoveResolution.Applied)
        val move = (resolution as VoiceMoveResolution.Applied).move
        assertEquals(6, move.from) // g1
        assertEquals(21, move.to) // f3
        assertEquals(PieceType.KNIGHT, move.pieceType)
    }

    @Test
    fun testVoicePawnMoveWithoutPieceWord() {
        val session = newSession()
        val resolution = session.resolveVoiceInput(listOf("е два е четыре"))
        assertTrue(resolution is VoiceMoveResolution.Applied)
        assertEquals(12 to 28, (resolution as VoiceMoveResolution.Applied).move.from to resolution.move?.to)
    }

    @Test
    fun testVoiceNotUnderstood() {
        val session = newSession()
        assertTrue(session.resolveVoiceInput(listOf("бла бла")) is VoiceMoveResolution.NotUnderstood)
    }

    @Test
    fun testPositionSnapshotHasUciHistory() {
        val session = newSession()
        session.apply(UiMove(12, 28))
        val position = session.positionSnapshot() as GamePosition.Chess
        assertEquals(CHESS_START_FEN, position.startFen)
        assertEquals(listOf("e2e4"), position.movesUci)
    }

    @Test
    fun testSaveStateCarriesStartFen() {
        val state = newSession().saveState()
        assertEquals(CHESS_STANDARD_RULES_ID, state.rulesId)
        assertEquals(CHESS_START_FEN, state.startFen)
    }

    @Test
    fun testRestoreZeroMoveCustomFen() {
        val fen = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = CHESS_STANDARD_RULES_ID,
            startCells = null,
            moves = emptyList(),
            startFen = fen,
        )

        val session = ChessSession.restore(saved)

        assertNotNull(session)
        assertEquals(0, session!!.plyCount)
        assertEquals(
            fen,
            (session.positionSnapshot() as GamePosition.Chess).startFen,
        )
    }

    @Test
    fun testVoiceColumnHVariants() {
        val expected = 15 to 31 // h2 -> h4
        for (phrase in listOf(
            "аш два аш четыре",
            "ха два ха четыре",
            "хэ два хэ четыре",
            "хе два хе четыре",
            "эйч два эйч четыре",
            "h2 h4",
            "аш2 аш4",
        )) {
            val parsed = ChessVoiceParser.parse(phrase) as ChessSpokenMove.Squares
            assertEquals(phrase, expected, parsed.fromUser to parsed.toUser)
        }
    }
}
