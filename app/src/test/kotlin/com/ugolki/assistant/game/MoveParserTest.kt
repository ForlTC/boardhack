package com.ugolki.assistant.game

import com.ugolki.assistant.engine.WHITE
import org.junit.Assert.assertEquals
import org.junit.Test

class MoveParserTest {

    private fun success(input: String): ParseResult.Success =
        MoveParser.parse(input) as ParseResult.Success

    private fun failure(input: String): ParseError =
        (MoveParser.parse(input) as ParseResult.Failure).error

    @Test
    fun testNumericSeparated() {
        assertEquals(ParseResult.Success(40, 41), MoveParser.parse("6 1 6 2"))
    }

    @Test
    fun testNumericCompact() {
        assertEquals(ParseResult.Success(40, 41), MoveParser.parse("61 62"))
    }

    @Test
    fun testNumericMixedTokens() {
        assertEquals(ParseResult.Success(40, 41), MoveParser.parse("6 16 2"))
    }

    @Test
    fun testAlgebraicLatin() {
        assertEquals(ParseResult.Success(9, 25), MoveParser.parse("b2 b4"))
    }

    @Test
    fun testAlgebraicWithDashAndArrow() {
        assertEquals(ParseResult.Success(9, 25), MoveParser.parse("b2-b4"))
        assertEquals(ParseResult.Success(9, 25), MoveParser.parse("b2 → b4"))
    }

    @Test
    fun testAlgebraicCyrillic() {
        assertEquals(ParseResult.Success(9, 25), MoveParser.parse("б2 б4"))
    }

    @Test
    fun testColumnHInText() {
        // Столбец h понимают и латиница, и кириллическое «х», и слово «аш».
        assertEquals(ParseResult.Success(15, 31), MoveParser.parse("h2 h4"))
        assertEquals(ParseResult.Success(15, 31), MoveParser.parse("х2 х4"))
    }

    @Test
    fun testColumnHSpokenVariants() {
        val expected = ParseResult.Success(15, 31) // h2 -> h4
        val phrases = listOf(
            "аш два аш четыре",
            "ха два ха четыре",
            "хэ два хэ четыре",
            "хе два хе четыре",
            "эйч два эйч четыре",
            "ашь два ашь четыре",
            "а ш два а ш четыре",
            "h2 h4",
        )
        for (phrase in phrases) {
            assertEquals(phrase, expected, MoveParser.parseSpoken(phrase))
        }
    }

    @Test
    fun testRussianNumberWords() {
        assertEquals(
            ParseResult.Success(40, 41),
            MoveParser.parse("шесть один шесть два"),
        )
    }

    @Test
    fun testRussianCompoundNumbers() {
        assertEquals(
            ParseResult.Success(40, 41),
            MoveParser.parse("шестьдесят один шестьдесят два"),
        )
    }

    @Test
    fun testFillerWords() {
        assertEquals(ParseResult.Success(9, 25), MoveParser.parse("на b2 b4"))
        assertEquals(ParseResult.Success(40, 41), MoveParser.parse("ход 6 1 6 2"))
    }

    @Test
    fun testOutOfRange() {
        assertEquals(ParseError.COORDINATE_OUT_OF_RANGE, failure("9 1 9 2"))
        assertEquals(ParseError.COORDINATE_OUT_OF_RANGE, failure("0 1 0 2"))
    }

    @Test
    fun testWrongNumberCount() {
        assertEquals(ParseError.WRONG_NUMBER_COUNT, failure("6 1 6"))
        assertEquals(ParseError.WRONG_NUMBER_COUNT, failure("6 1 6 2 3"))
        assertEquals(ParseError.WRONG_NUMBER_COUNT, failure("b2"))
        assertEquals(ParseError.WRONG_NUMBER_COUNT, failure("b2 b4 b6"))
    }

    @Test
    fun testUnknownToken() {
        assertEquals(ParseError.UNKNOWN_TOKEN, failure("привет"))
        assertEquals(ParseError.COORDINATE_OUT_OF_RANGE, failure("b9 b2"))
    }

    @Test
    fun testMixedFormats() {
        assertEquals(ParseError.MIXED_FORMATS, failure("b2 6 2"))
        assertEquals(ParseError.MIXED_FORMATS, failure("6 1 b4"))
    }

    @Test
    fun testEmptyInput() {
        assertEquals(ParseError.EMPTY, failure(""))
        assertEquals(ParseError.EMPTY, failure("   "))
    }

    @Test
    fun testAllOpeningMovesRoundTripForBothSeats() {
        for (seat in listOf(Seat.WHITE, Seat.BLACK)) {
            val session = GameSession(seat = seat)
            val legal = session.legalMoves()
            assertEquals(12, legal.size)

            for (move in legal) {
                val expected = ParseResult.Success(
                    fromUser = seat.toUser(move.from),
                    toUser = seat.toUser(move.to),
                )

                val algebraic =
                    "${seat.userSquareName(move.from)} ${seat.userSquareName(move.to)}"
                assertEquals(
                    "algebraic $algebraic for $seat",
                    expected,
                    MoveParser.parse(algebraic),
                )

                val numeric =
                    "${seat.userRow(move.from)} ${seat.userCol(move.from)} " +
                        "${seat.userRow(move.to)} ${seat.userCol(move.to)}"
                assertEquals(
                    "numeric $numeric for $seat",
                    expected,
                    MoveParser.parse(numeric),
                )

                val compact =
                    "${seat.userRow(move.from)}${seat.userCol(move.from)} " +
                        "${seat.userRow(move.to)}${seat.userCol(move.to)}"
                assertEquals(
                    "compact $compact for $seat",
                    expected,
                    MoveParser.parse(compact),
                )
            }
        }
    }

    @Test
    fun testUserFrameNumericCoordinates() {
        // Пользовательские 6 1 6 2 всегда означают строку 6, столбец 1 ->
        // строку 6, столбец 2, независимо от стороны.
        val coords = success("6 1 6 2")
        assertEquals(40, coords.fromUser)
        assertEquals(41, coords.toUser)

        val session = GameSession(seat = Seat.BLACK)
        val move = MoveParser.parse("b2 b4") as ParseResult.Success
        assertEquals(Seat.BLACK.toEngine(9), session.seat.toEngine(move.fromUser))
        assertEquals(WHITE, session.sideToMove)
    }
}
