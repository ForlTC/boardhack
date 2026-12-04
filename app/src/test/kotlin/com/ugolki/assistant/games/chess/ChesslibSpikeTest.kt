package com.ugolki.assistant.games.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Спайк Этапа 0: проверка chesslib как источника правил шахмат
 * (легальность ходов, perft-золото, FEN, статусы мата/пата, рокировка, превращение).
 * Движком поиска будет Stockfish (UCI), chesslib отвечает только за правила.
 */
class ChesslibSpikeTest {

    private fun perft(board: Board, depth: Int): Long {
        if (depth == 0) return 1
        var nodes = 0L
        for (move in board.legalMoves()) {
            board.doMove(move)
            nodes += perft(board, depth - 1)
            board.undoMove()
        }
        return nodes
    }

    @Test
    fun testInitialPositionMovesCount() {
        assertEquals(20, Board().legalMoves().size)
    }

    @Test
    fun testPerftGold() {
        // Золотые значения perft из начальной позиции
        assertEquals(20L, perft(Board(), 1))
        assertEquals(400L, perft(Board(), 2))
        assertEquals(8902L, perft(Board(), 3))
        assertEquals(197281L, perft(Board(), 4))
    }

    @Test
    fun testPerftKiwipete() {
        // Известная сложная позиция (Kiwipete)
        val board = Board()
        board.loadFromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        assertEquals(48L, perft(board, 1))
        assertEquals(2039L, perft(board, 2))
        assertEquals(97862L, perft(board, 3))
    }

    @Test
    fun testFenRoundTrip() {
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        val board = Board()
        board.loadFromFen(fen)
        assertEquals(fen, board.fen)
    }

    @Test
    fun testMateDetection() {
        // Дураковский мат: 1. f3 e5 2. g4 Qh4#
        val board = Board()
        assertTrue(board.doMove("f3"))
        assertTrue(board.doMove("e5"))
        assertTrue(board.doMove("g4"))
        assertTrue(board.doMove("Qh4"))
        assertTrue(board.isMated)
        assertEquals(Side.WHITE, board.sideToMove)
    }

    @Test
    fun testCastlingInLegalMoves() {
        // Kiwipete: у белых оба права на рокировку
        val board = Board()
        board.loadFromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        val longCastle = board.legalMoves().any {
            it.from == Square.E1 && it.to == Square.C1
        }
        val shortCastle = board.legalMoves().any {
            it.from == Square.E1 && it.to == Square.G1
        }
        assertTrue(longCastle)
        assertTrue(shortCastle)
    }

    @Test
    fun testPromotionInLegalMoves() {
        val board = Board()
        board.loadFromFen("8/P7/8/8/8/8/k6K/8 w - - 0 1")
        val promotions = board.legalMoves().filter { it.promotion != Piece.NONE }
        assertEquals(4, promotions.size)
        assertEquals(
            setOf("QUEEN", "ROOK", "BISHOP", "KNIGHT"),
            promotions.map { it.promotion.name.removePrefix("WHITE_") }.toSet(),
        )
    }

    @Test
    fun testStalemateDetection() {
        // Пат: чёрный король без ходов
        val board = Board()
        board.loadFromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertFalse(board.isMated)
        assertTrue(board.isStaleMate)
    }
}
