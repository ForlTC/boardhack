package com.ugolki.assistant.i18n

import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.game.ParseResult
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameMenu
import com.ugolki.assistant.voice.SpeechPhrases
import com.ugolki.assistant.voice.VoiceCommandExpander
import com.ugolki.assistant.voice.VoiceDefaults
import com.ugolki.assistant.voice.toSpeechText
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.ui.GameUiState
import com.ugolki.assistant.ui.copyGeneralSettingsFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Локализация: язык системы, порядок игр, английские реплики и разбор. */
class LocalizationTest {

    @Test
    fun systemLanguageTagMapsToSupportedLanguage() {
        assertEquals(AppLanguage.EN, AppLanguage.fromSystemTag("en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromSystemTag("en-US"))
        assertEquals(AppLanguage.RU, AppLanguage.fromSystemTag("ru-RU"))
        // Незнакомый язык системы обслуживается английским по умолчанию.
        assertEquals(AppLanguage.EN, AppLanguage.fromSystemTag("de"))
        assertEquals(AppLanguage.EN, AppLanguage.fromSystemTag(null))
    }

    @Test
    fun storageRoundTrip() {
        assertEquals(AppLanguage.EN, AppLanguage.fromStorage("EN"))
        assertEquals(AppLanguage.RU, AppLanguage.fromStorage("RU"))
        assertEquals(null, AppLanguage.fromStorage("FR"))
        assertEquals(null, AppLanguage.fromStorage(null))
    }

    @Test
    fun gameMenuStartsWithChess() {
        val items = GameMenu.items()
        assertEquals(GameId.CHESS, items.first().id)
        assertEquals(listOf(GameId.CHESS, GameId.DRAUGHTS, GameId.CORNERS), items.map { it.id })
        assertEquals(GameId.CHESS, GameMenu.defaultGame)
    }

    @Test
    fun everyGameHasBothNames() {
        for (language in AppLanguage.entries) {
            for (game in GameId.entries) {
                assertTrue(game.displayName(language).isNotBlank())
            }
        }
        assertEquals("Chess", GameId.CHESS.displayName(AppLanguage.EN))
        assertEquals("Шахматы", GameId.CHESS.displayName(AppLanguage.RU))
    }

    @Test
    fun englishNumericMoveIsParsed() {
        val parsed = MoveParser.parseSpoken("b two b four")
        assertTrue("не разобрано: $parsed", parsed is ParseResult.Success)
        parsed as ParseResult.Success
        assertEquals(1 * 8 + 1, parsed.fromUser)
        assertEquals(3 * 8 + 1, parsed.toUser)
    }

    @Test
    fun englishDigitsAreParsedAsNumericForm() {
        val parsed = MoveParser.parse("six one six two")
        assertTrue("не разобрано: $parsed", parsed is ParseResult.Success)
        parsed as ParseResult.Success
        // «столбец строка»: 61 = f1, 62 = f2.
        assertEquals(40, parsed.fromUser)
        assertEquals(41, parsed.toUser)
    }

    @Test
    fun englishPhrasesUseEnglishDefaults() {
        val en = SpeechPhrases.defaults(AppLanguage.EN)
        val ru = SpeechPhrases.defaults(AppLanguage.RU)
        assertTrue(en.moveApplied.contains(SpeechPhrases.MOVE_TOKEN_EN))
        assertTrue(ru.moveApplied.contains(SpeechPhrases.MOVE_TOKEN))
        assertNotEquals(ru.askFrom, en.askFrom)
        assertEquals("From", en.askFrom)
    }

    @Test
    fun voiceDefaultsDifferPerLanguage() {
        assertNotEquals(
            VoiceDefaults.cancelCommand(AppLanguage.RU),
            VoiceDefaults.cancelCommand(AppLanguage.EN),
        )
        assertNotEquals(
            VoiceDefaults.repeatCommand(AppLanguage.RU),
            VoiceDefaults.repeatCommand(AppLanguage.EN),
        )
    }

    @Test
    fun englishExpanderUsesEnglishCanonicalWords() {
        val phrases = SpeechPhrases(letterCommands = mapOf("a" to "alpha"))
        val expanded = VoiceCommandExpander.expand(
            results = listOf("alpha one alpha three"),
            phrases = phrases,
            language = AppLanguage.EN,
        )
        assertTrue("нет раскрытой фразы: $expanded", expanded.contains("a one a three"))
    }

    @Test
    fun switchingGameKeepsLanguage() {
        val previous = GameUiState(
            language = AppLanguage.EN,
            games = GameMenu.items(AppLanguage.EN),
        )
        val next = GameUiState(
            language = AppLanguage.RU,
            currentGame = GameId.CORNERS,
        ).copyGeneralSettingsFrom(previous)
        assertEquals(AppLanguage.EN, next.language)
        assertEquals(GameMenu.items(AppLanguage.EN), next.games)
    }

    @Test
    fun englishMoveSpeechUsesLatinNames() {
        val text = Move(9, 25).toSpeechText(Seat.WHITE, AppLanguage.EN)
        assertEquals("b two — b four", text)
        assertEquals(
            "би два — би четыре",
            Move(9, 25).toSpeechText(Seat.WHITE, AppLanguage.RU),
        )
    }
}
