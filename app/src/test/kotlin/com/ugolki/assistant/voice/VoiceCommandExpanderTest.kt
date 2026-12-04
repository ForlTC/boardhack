package com.ugolki.assistant.voice

import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.games.chess.ChessVoiceParser
import com.ugolki.assistant.games.draughts.DraughtsVoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Пользовательские команды букв и цифр должны пониматься так же, как
 * команды отмены и повтора: по вхождению в фразу, с любым числом слов,
 * пунктуацией и «ё».
 */
class VoiceCommandExpanderTest {

    private val phrases = SpeechPhrases(
        letterCommands = mapOf(
            "a" to "ангел",
            "b" to "буква б",
            "c" to "си",
        ),
        digitCommands = mapOf(
            "1" to "единица",
            "2" to "двойка",
            "3" to "три-ёжки",
        ),
    )

    @Test
    fun testExpandsCustomLetterAndDigit() {
        val out = VoiceCommandExpander.expand(listOf("ангел двойка"), phrases)
        assertTrue("исходная фраза теряется", out.any { it == "ангел двойка" })
        assertTrue("команда не раскрылась: $out", out.any { it == "эй два" })
    }

    /** Многословная команда заменяется целиком. */
    @Test
    fun testMultiWordCommand() {
        val out = VoiceCommandExpander.expand(listOf("буква б три"), phrases)
        assertTrue(out.any { it == "би три" })
    }

    /** Длинная команда приоритетнее короткой: «си» не съедает «си три». */
    @Test
    fun testLongerCommandWins() {
        val out = VoiceCommandExpander.expand(listOf("си двойка"), phrases)
        assertTrue("команда столбца c: $out", out.any { it == "си два" })
    }

    /** Пунктуация не мешает: команда находится внутри фразы. */
    @Test
    fun testPunctuationAndYo() {
        val out = VoiceCommandExpander.expand(listOf("ход с единицы на двойку!"), phrases)
        assertTrue("падежи не раскрылись: $out", out.any { it.contains("с один на два") })
    }

    /** Точное совпадение тоже работает. */
    @Test
    fun testExactWordsStillWork() {
        val out = VoiceCommandExpander.expand(listOf("единица двойка"), phrases)
        assertTrue(out.any { it == "один два" })
    }

    /** Слово, в котором команда — лишь начало, не считается командой. */
    @Test
    fun testPartialWordIsNotACommand() {
        val out = VoiceCommandExpander.expand(listOf("двойканыч"), phrases)
        assertEquals(listOf("двойканыч"), out)
    }

    @Test
    fun testEmptyCommandsReturnInput() {
        val results = listOf("би два би четыре")
        assertEquals(results, VoiceCommandExpander.expand(results, SpeechPhrases()))
    }

    /** Раскрытая фраза разбирается всеми тремя парсерами как координаты. */
    @Test
    fun testExpandedPhraseParsesInAllGames() {
        val expanded = VoiceCommandExpander.expand(
            listOf("ангел единица буква б двойка"),
            phrases,
        ).filter { it != "ангел единица буква б двойка" }
        assertTrue(expanded.isNotEmpty())
        val phrase = expanded.first()
        assertEquals("эй один би два", phrase)

        // Уголки: a1 → b2 (второе вхождение берётся как «куда»).
        val corners = MoveParser.parseSpoken(phrase)
        assertTrue("уголки не разобрали: $corners", corners is com.ugolki.assistant.game.ParseResult.Success)
        val move = corners as com.ugolki.assistant.game.ParseResult.Success
        assertEquals(0, move.fromUser)
        assertEquals(9, move.toUser)

        // Шахматы.
        val chess = ChessVoiceParser.parse(phrase)
        assertTrue("шахматы не разобрали", chess is com.ugolki.assistant.games.chess.ChessSpokenMove.Squares)

        // Шашки.
        val draughts = DraughtsVoiceParser.parse(phrase)
        assertTrue("шашки не разобрали", draughts is com.ugolki.assistant.games.draughts.DraughtsSpokenMove.Route)
    }

    /** Раскрытая фраза с цифрами: «единица» → ряд 1. */
    @Test
    fun testDigitsOnly() {
        val out = VoiceCommandExpander.expand(listOf("единица и двойка"), phrases)
        assertTrue(out.any { it == "один и два" })
        assertFalse("исходная фраза остаётся", out.size == 1 && out.first() == "единица и двойка")
    }
}