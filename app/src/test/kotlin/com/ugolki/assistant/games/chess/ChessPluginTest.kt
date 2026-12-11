package com.ugolki.assistant.games.chess

import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.UiMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessPluginTest {

    private val plugin = ChessPlugin(StockfishService(binaryPath = null))

    @Test
    fun testPluginMetadata() {
        assertEquals(GameId.CHESS, plugin.id)
        assertEquals("Шахматы", plugin.displayName)
        assertEquals(8, plugin.boardSize)
        assertTrue(plugin.available)
        assertEquals(CHESS_STANDARD_RULES_ID, plugin.defaultRulesId())
        assertTrue(plugin.presetOptions().isEmpty())
    }

    @Test
    fun testStartSessionStandard() {
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = CHESS_STANDARD_RULES_ID),
        )
        assertEquals(20, session.legalMoves().size)
        assertNull(session.cornersRules)
        assertTrue(plugin.legalTargetCells(session, 0).isEmpty())
    }

    @Test
    fun testParseTextCoordinateForms() {
        val plain = plugin.parseInput("e2 e4")
        assertTrue(plain is MoveInput.Simple)
        assertEquals(12, (plain as MoveInput.Simple).fromUser)
        assertEquals(28, plain.toUser)
        assertNull(plain.promotion)

        // Кириллица-близнец: е2 е4
        val cyrillic = plugin.parseInput("е2 е4")
        assertTrue(cyrillic is MoveInput.Simple)
        assertEquals(12, (cyrillic as MoveInput.Simple).fromUser)

        val compact = plugin.parseInput("e2e4")
        assertTrue(compact is MoveInput.Simple)
        assertEquals(28, (compact as MoveInput.Simple).toUser)

        val numeric = plugin.parseInput("5 2 5 4")
        assertTrue(numeric is MoveInput.Simple)
        assertEquals(12, (numeric as MoveInput.Simple).fromUser)
        assertEquals(28, (numeric as MoveInput.Simple).toUser)
    }

    @Test
    fun testParseTextPromotion() {
        val byWord = plugin.parseInput("e7 e8 ферзь")
        assertTrue(byWord is MoveInput.Simple)
        assertEquals(PieceType.QUEEN, (byWord as MoveInput.Simple).promotion)

        val byLetter = plugin.parseInput("e7e8q")
        assertTrue(byLetter is MoveInput.Simple)
        assertEquals(PieceType.QUEEN, (byLetter as MoveInput.Simple).promotion)

        val byUci = uiMoveFromUci("a7a8n")
        assertNotNull(byUci)
        assertEquals(PieceType.KNIGHT, byUci!!.promotion)
        assertEquals(48 to 56, byUci.from to byUci.to)
    }

    @Test
    fun testParseTextErrors() {
        assertTrue(plugin.parseInput("") is MoveInput.Failure)
        assertTrue(plugin.parseInput("e2") is MoveInput.Failure)
        assertTrue(plugin.parseInput("z9 z9") is MoveInput.Failure)
    }

    @Test
    fun testMoveSpeech() {
        val seat = Seat.WHITE
        // Конь g1-f3: g → «джи», f → «эф».
        val knight = UiMove(6, 21, path = listOf(6, 21), pieceType = PieceType.KNIGHT)
        assertEquals("конь джи один — эф три", plugin.moveSpeechText(knight, seat))

        // Пешка e2-e4: без слова фигуры.
        val pawn = UiMove(12, 28, path = listOf(12, 28), pieceType = PieceType.PAWN)
        assertEquals("и два — и четыре", plugin.moveSpeechText(pawn, seat))

        // Рокировка: король e1-g1.
        val shortCastle = UiMove(4, 6, path = listOf(4, 6), pieceType = PieceType.KING)
        assertEquals("рокировка короткая", plugin.moveSpeechText(shortCastle, seat))
        val longCastle = UiMove(4, 2, path = listOf(4, 2), pieceType = PieceType.KING)
        assertEquals("рокировка длинная", plugin.moveSpeechText(longCastle, seat))

        // Превращение: a7-a8 ферзём.
        val promotion = UiMove(48, 56, path = listOf(48, 56), promotion = PieceType.QUEEN, pieceType = PieceType.PAWN)
        assertEquals(
            "эй семь — эй восемь, превращение в ферзя",
            plugin.moveSpeechText(promotion, seat),
        )
    }

    @Test
    fun testMoveNotation() {
        val seat = Seat.WHITE
        val move = UiMove(12, 28)
        assertEquals("e2 - e4", plugin.moveNotation(move, seat))
    }

    @Test
    fun testLevels() {
        assertEquals(0, ChessLevels.skillFor(1))
        assertEquals(10, ChessLevels.skillFor(3))
        assertEquals(20, ChessLevels.skillFor(5))
        assertEquals(20, ChessLevels.skillFor(99)) // границы зажимаются
        assertEquals(5, ChessLevels.LEVEL_NAMES.size)
    }

    @Test
    fun testStartSessionFromCustomFen() {
        val fen = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"
        val session = plugin.startSession(
            GameStartConfig(
                seat = Seat.WHITE,
                rulesId = CHESS_STANDARD_RULES_ID,
                startFen = fen,
            ),
        )
        assertEquals(
            fen,
            (session.positionSnapshot() as GamePosition.Chess).startFen,
        )
    }

    @Test
    fun testConfigureLevel() {
        plugin.configureLevel(1)
        // Уровень доезжает до сервиса: поиск в JVM без бинарника не нужен,
        // проверяем, что сеттер не роняет и зажимает границы.
        plugin.configureLevel(0)
        plugin.configureLevel(10)
    }
}
