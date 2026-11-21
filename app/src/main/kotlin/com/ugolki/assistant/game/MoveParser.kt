package com.ugolki.assistant.game

/**
 * Разбор хода, который ввёл или произнёс пользователь.
 *
 * Поддерживаются две формы:
 * - числовая: строка и столбец, `6 1 6 2` или `61 62`;
 * - шахматная: буква столбца и номер строки, `b2 b4`, `b2-b4`, `b2 → b4`.
 *
 * Числа можно писать словами: `шесть один шесть два`,
 * `шестьдесят один шестьдесят два`. Парсер не проверяет легальность хода —
 * это делает [GameSession], потому что для проверки нужна позиция.
 */
sealed interface ParseResult {
    data class Success(val fromUser: Int, val toUser: Int) : ParseResult
    data class Failure(val error: ParseError) : ParseResult
}

enum class ParseError {
    EMPTY,
    WRONG_NUMBER_COUNT,
    COORDINATE_OUT_OF_RANGE,
    UNKNOWN_TOKEN,
    MIXED_FORMATS,
}

object MoveParser {

    private val ALGEBRAIC = Regex("^([a-hа-з])([1-8])$")
    private val ALGEBRAIC_OUT_OF_RANGE = Regex("^[a-hа-з][0-9]+$")

    private val FILLERS = setOf(
        "ход", "ходит", "пойти", "перейти", "сделать",
        "с", "со", "на", "и", "а", "в", "из", "от", "до", "по",
        "пожалуйста", "клетка", "клетки", "клетку", "стрелка",
        "move", "to", "from",
    )

    private val UNITS = mapOf(
        "ноль" to 0, "нуль" to 0,
        "один" to 1, "одна" to 1, "одно" to 1,
        "два" to 2, "две" to 2,
        "три" to 3, "четыре" to 4, "пять" to 5,
        "шесть" to 6, "семь" to 7, "восемь" to 8, "девять" to 9,
    )

    private val TEENS = mapOf(
        "десять" to 10,
        "одиннадцать" to 11, "двенадцать" to 12, "тринадцать" to 13,
        "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16,
        "семнадцать" to 17, "восемнадцать" to 18,
        "девятнадцать" to 19,
    )

    private val TENS = mapOf(
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40,
        "пятьдесят" to 50, "шестьдесят" to 60, "семьдесят" to 70,
        "восемьдесят" to 80, "девяносто" to 90,
    )

    fun parse(input: String): ParseResult {
        val normalized = normalize(input)
        if (normalized.isBlank()) return ParseResult.Failure(ParseError.EMPTY)

        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        val hasAlgebraic = tokens.any { ALGEBRAIC.matches(it) }
        return if (hasAlgebraic) parseAlgebraic(tokens) else parseNumeric(tokens)
    }

    private fun parseAlgebraic(tokens: List<String>): ParseResult {
        val squares = mutableListOf<Int>()
        for (token in tokens) {
            if (token in FILLERS) continue
            val match = ALGEBRAIC.matchEntire(token)
            if (match != null) {
                val file = fileIndex(match.groupValues[1][0])
                val rank = match.groupValues[2][0] - '1'
                squares += rank * 8 + file
                continue
            }
            return ParseResult.Failure(
                when {
                    ALGEBRAIC_OUT_OF_RANGE.matches(token) -> ParseError.COORDINATE_OUT_OF_RANGE
                    token.all { it in '0'..'9' } -> ParseError.MIXED_FORMATS
                    else -> ParseError.UNKNOWN_TOKEN
                },
            )
        }
        if (squares.size != 2) return ParseResult.Failure(ParseError.WRONG_NUMBER_COUNT)
        return ParseResult.Success(squares[0], squares[1])
    }

    private fun parseNumeric(tokens: List<String>): ParseResult {
        val digits = StringBuilder()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            if (token in FILLERS) {
                index++
                continue
            }

            if (ALGEBRAIC.matches(token)) {
                return ParseResult.Failure(ParseError.MIXED_FORMATS)
            }

            val number = wordToNumber(token)
            if (number != null) {
                if (number in 20..90 && number % 10 == 0 && index + 1 < tokens.size) {
                    val unit = wordToNumber(tokens[index + 1])
                    if (unit != null && unit in 1..9) {
                        digits.append(number + unit)
                        index += 2
                        continue
                    }
                }
                digits.append(number)
                index++
                continue
            }

            if (token.all { it in '0'..'9' }) {
                digits.append(token)
                index++
                continue
            }

            return ParseResult.Failure(ParseError.UNKNOWN_TOKEN)
        }

        if (digits.length != 4) return ParseResult.Failure(ParseError.WRONG_NUMBER_COUNT)

        val values = digits.map { it - '0' }
        if (values.any { it !in 1..8 }) {
            return ParseResult.Failure(ParseError.COORDINATE_OUT_OF_RANGE)
        }

        val fromUser = (values[0] - 1) * 8 + (values[1] - 1)
        val toUser = (values[2] - 1) * 8 + (values[3] - 1)
        return ParseResult.Success(fromUser, toUser)
    }

    private fun normalize(input: String): String {
        val text = input.lowercase().replace('ё', 'е')
        val builder = StringBuilder(text.length)
        var lastWasSpace = true
        for (char in text) {
            val keep = char in 'a'..'z' || char in 'а'..'я' || char in '0'..'9'
            if (keep) {
                builder.append(char)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                builder.append(' ')
                lastWasSpace = true
            }
        }
        return builder.toString().trim()
    }

    private fun wordToNumber(token: String): Int? =
        UNITS[token] ?: TEENS[token] ?: TENS[token]

    private fun fileIndex(char: Char): Int = when (char) {
        in 'a'..'h' -> char - 'a'
        'а' -> 0
        'б' -> 1
        'в' -> 2
        'г' -> 3
        'д' -> 4
        'е' -> 5
        'ж' -> 6
        'з' -> 7
        else -> -1
    }
}
