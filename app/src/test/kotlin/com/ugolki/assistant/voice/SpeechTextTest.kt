package com.ugolki.assistant.voice

import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.game.Seat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun testWhiteMoveSpeechText() {
        // b2 → d4 за белых: userSq = engineSq
        val move = Move(9, 27) // b2 → d4 (row 1 col 1 → row 3 col 3)
        assertEquals("би два — ди четыре", move.toSpeechText(Seat.WHITE))
    }

    @Test
    fun testBlackMoveSpeechText() {
        // За чёрных координаты инвертируются: toUser(9) = 54 (g7), toUser(25) = 38 (e5)
        // userSq 54: row = 54/8 = 6, col = 54%8 = 6 → файл 6 = "джи", ранг 7 = "семь"
        // userSq 38: row = 38/8 = 4, col = 38%8 = 6 → файл 6 = "джи", ранг 5 = "пять"
        val move = Move(9, 25)
        val text = move.toSpeechText(Seat.BLACK)
        assertEquals("джи семь — джи пять", text)
    }

    @Test
    fun testAllFiles() {
        val seat = Seat.WHITE
        val expectedFiles = listOf("эй", "би", "си", "ди", "и", "эф", "джи", "аш")
        for (file in 0 until 8) {
            val userSq = file // row 0 (rank 1), col = file
            val move = Move(userSq, userSq + 8) // step up
            val text = move.toSpeechText(seat)
            assertTrue(text.startsWith("${expectedFiles[file]} один — "))
        }
    }

    @Test
    fun testAllRanks() {
        val seat = Seat.WHITE
        val expectedRanks = listOf("один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь")
        for (rank in 0 until 8) {
            val userSq = rank * 8 // col 0 (file a), row = rank
            val move = Move(userSq, userSq + 1) // step right
            val text = move.toSpeechText(seat)
            assertTrue(text.startsWith("эй ${expectedRanks[rank]} — "))
        }
    }
}
