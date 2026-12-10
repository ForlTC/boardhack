package com.ugolki.assistant.voice

import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.i18n.AppLanguage

/**
 * Перевод хода в строку для TTS в пользовательской системе координат.
 *
 * По-русски буквы столбцов записаны русскими буквами, чтобы русский голос
 * произносил их так, как они выглядят на доске: a→«эй», b→«би», c→«си»,
 * d→«ди», e→«и», f→«эф», g→«джи», h→«аш»; цифры — русскими словами.
 * По-английски буквы и цифры называются как есть: «b two».
 *
 * `b2 → d4` озвучивается как «би два — ди четыре» или «b two — d four».
 */
fun Move.toSpeechText(seat: Seat, language: AppLanguage = AppLanguage.RU): String {
    val fromUser = seat.toUser(from)
    val toUser = seat.toUser(to)
    return "${userSquareSpeech(fromUser, language)} — ${userSquareSpeech(toUser, language)}"
}

/** Озвучка одной пользовательской клетки: «би два» или «b two». */
internal fun userSquareSpeech(userSq: Int, language: AppLanguage = AppLanguage.RU): String =
    "${fileName(userSq, language)} ${rankName(userSq, language)}"

private fun fileName(userSq: Int, language: AppLanguage): String {
    val file = userSq % 8
    if (language == AppLanguage.EN) return ('a' + file).toString()
    return when (file) {
        0 -> "эй"
        1 -> "би"
        2 -> "си"
        3 -> "ди"
        4 -> "и"
        5 -> "эф"
        6 -> "джи"
        7 -> "аш"
        else -> throw IllegalArgumentException("bad file $userSq")
    }
}

private fun rankName(userSq: Int, language: AppLanguage): String {
    val rank = userSq / 8 + 1
    if (language == AppLanguage.EN) {
        return when (rank) {
            1 -> "one"
            2 -> "two"
            3 -> "three"
            4 -> "four"
            5 -> "five"
            6 -> "six"
            7 -> "seven"
            8 -> "eight"
            else -> throw IllegalArgumentException("bad rank $userSq")
        }
    }
    return when (rank) {
        1 -> "один"
        2 -> "два"
        3 -> "три"
        4 -> "четыре"
        5 -> "пять"
        6 -> "шесть"
        7 -> "семь"
        8 -> "восемь"
        else -> throw IllegalArgumentException("bad rank $userSq")
    }
}
