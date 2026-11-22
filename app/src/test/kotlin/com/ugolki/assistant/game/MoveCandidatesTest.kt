package com.ugolki.assistant.game

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveCandidatesTest {

    @Test
    fun testSingleCandidateIsApplied() {
        val session = GameSession(seat = Seat.WHITE)
        val legal = session.legalMoves()
        assertTrue(legal.isNotEmpty())

        val move = legal.first()
        val fromUser = Seat.WHITE.userSquareName(move.from)
        val toUser = Seat.WHITE.userSquareName(move.to)
        val input = "$fromUser $toUser"

        val candidate = MoveCandidates.candidatesFor(session, listOf(input))
        assertTrue(candidate is MoveCandidate.Applied)
        assertEquals(move.from, (candidate as MoveCandidate.Applied).move.from)
        assertEquals(move.to, (candidate as MoveCandidate.Applied).move.to)
    }

    @Test
    fun testNoCandidateIsNotUnderstood() {
        val session = GameSession(seat = Seat.WHITE)
        val candidate = MoveCandidates.candidatesFor(session, listOf("привет"))
        assertTrue(candidate is MoveCandidate.NotUnderstood)
    }

    @Test
    fun testEmptySessionIsNotUnderstood() {
        val session = GameSession(seat = Seat.WHITE, initialBoard = Board.empty())
        val candidate = MoveCandidates.candidatesFor(session, listOf("a1 a2"))
        assertTrue(candidate is MoveCandidate.NotUnderstood)
    }

    @Test
    fun testNumericInput() {
        val session = GameSession(seat = Seat.WHITE)
        val legal = session.legalMoves()
        val move = legal.first()
        val fromRow = Seat.WHITE.userRow(move.from)
        val fromCol = Seat.WHITE.userCol(move.from)
        val toRow = Seat.WHITE.userRow(move.to)
        val toCol = Seat.WHITE.userCol(move.to)
        val input = "$fromRow $fromCol $toRow $toCol"

        val candidate = MoveCandidates.candidatesFor(session, listOf(input))
        assertTrue(candidate is MoveCandidate.Applied)
        assertEquals(move.from, (candidate as MoveCandidate.Applied).move.from)
        assertEquals(move.to, (candidate as MoveCandidate.Applied).move.to)
    }

    @Test
    fun testCyrillicInputForBlackSeat() {
        val blackSession = GameSession(seat = Seat.BLACK)
        val blackLegal = blackSession.legalMoves()
        val blackMove = blackLegal.first()
        val blackFrom = Seat.BLACK.userSquareName(blackMove.from)
        val blackTo = Seat.BLACK.userSquareName(blackMove.to)
        val blackInput = "$blackFrom $blackTo"

        val candidate = MoveCandidates.candidatesFor(blackSession, listOf(blackInput))
        assertTrue(candidate is MoveCandidate.Applied)
        assertEquals(blackMove.from, (candidate as MoveCandidate.Applied).move.from)
        assertEquals(blackMove.to, (candidate as MoveCandidate.Applied).move.to)
    }

    /** «b2» → «бэ два», как это произносит TTS и как это повторят голосом. */
    private fun spokenSquare(squareName: String): String {
        val fileWords = mapOf(
            'a' to "эй", 'b' to "би", 'c' to "си", 'd' to "ди",
            'e' to "и", 'f' to "эф", 'g' to "джи", 'h' to "аш",
        )
        val rankWords = mapOf(
            '1' to "один", '2' to "два", '3' to "три", '4' to "четыре",
            '5' to "пять", '6' to "шесть", '7' to "семь", '8' to "восемь",
        )
        val file = fileWords.getValue(squareName[0])
        val rank = rankWords.getValue(squareName[1])
        return "$file $rank"
    }

    private fun appliedMove(candidate: MoveCandidate): Move {
        assertTrue("ожидали Applied, было: $candidate", candidate is MoveCandidate.Applied)
        return (candidate as MoveCandidate.Applied).move
    }

    @Test
    fun testSpokenPhraseWithFillerWords() {
        val session = GameSession(seat = Seat.WHITE)
        val move = session.legalMoves().first()
        val from = spokenSquare(Seat.WHITE.userSquareName(move.from))
        val to = spokenSquare(Seat.WHITE.userSquareName(move.to))

        val candidate = MoveCandidates.candidatesFor(
            session,
            listOf("ход $from на $to пожалуйста"),
        )
        assertEquals(move, appliedMove(candidate))
    }

    @Test
    fun testSpokenEnglishLetterNames() {
        val session = GameSession(seat = Seat.WHITE)
        val move = session.legalMoves().first()
        val from = spokenSquare(Seat.WHITE.userSquareName(move.from))
        val to = spokenSquare(Seat.WHITE.userSquareName(move.to))

        val candidate = MoveCandidates.candidatesFor(session, listOf(from + " " + to))
        assertEquals(move, appliedMove(candidate))
    }

    @Test
    fun testSpokenHomophones() {
        // Омофоны «бе»/«де» вместо «бэ»/«дэ»: b2 → d2 — прыжок через c2.
        val session = GameSession(seat = Seat.WHITE)
        val candidate = MoveCandidates.candidatesFor(session, listOf("бе два де два"))
        val applied = appliedMove(candidate)
        assertEquals(9, applied.from) // b2
        assertEquals(11, applied.to) // d2
    }

    @Test
    fun testSpokenNumericWordsWithNoise() {
        val session = GameSession(seat = Seat.WHITE)
        val move = session.legalMoves().first()
        val seat = Seat.WHITE
        val spoken = "так " +
            "${seat.userRow(move.from)} ${seat.userCol(move.from)} " +
            "эээ " +
            "${seat.userRow(move.to)} ${seat.userCol(move.to)}"

        val candidate = MoveCandidates.candidatesFor(session, listOf(spoken))
        assertEquals(move, appliedMove(candidate))
    }

    @Test
    fun testSpokenCompactDigits() {
        val session = GameSession(seat = Seat.WHITE)
        val move = session.legalMoves().first()
        val seat = Seat.WHITE
        val spoken = "${seat.userRow(move.from)}${seat.userCol(move.from)} " +
            "${seat.userRow(move.to)}${seat.userCol(move.to)}"

        val candidate = MoveCandidates.candidatesFor(session, listOf(spoken))
        assertEquals(move, appliedMove(candidate))
    }
}
