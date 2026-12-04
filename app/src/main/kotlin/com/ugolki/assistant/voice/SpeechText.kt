package com.ugolki.assistant.voice

import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.game.Seat

/**
 * Перевод хода в строку для TTS в пользовательской системе координат.
 *
 * Буквы столбцов — английские имена латинских букв, записанные русскими
 * буквами, чтобы русский голос произносил их так, как они выглядят на доске:
 * a→«эй», b→«би», c→«си», d→«ди», e→«и», f→«эф», g→«джи», h→«аш».
 * Цифры — русскими словами.
 *
 * `b2 → d4` озвучивается как «би два — ди четыре».
 */
fun Move.toSpeechText(seat: Seat): String {
    val fromUser = seat.toUser(from)
    val toUser = seat.toUser(to)
    return "${fileName(fromUser)} ${rankName(fromUser)} — ${fileName(toUser)} ${rankName(toUser)}"
}

/** Озвучка одной пользовательской клетки: «би два». */
internal fun userSquareSpeech(userSq: Int): String =
    "${fileName(userSq)} ${rankName(userSq)}"

private fun fileName(userSq: Int): String = when (userSq % 8) {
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

private fun rankName(userSq: Int): String = when (userSq / 8 + 1) {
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
