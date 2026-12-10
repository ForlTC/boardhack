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
 *
 * Для речи есть отдельный вход [parseSpoken]: он вытаскивает квадраты
 * «откуда» и «куда» из фразы с лишними словами (`ход бэ два на бэ четыре`).
 */
sealed interface ParseResult {
    /**
     * Ход по клеткам в рамке пользователя. [promotion] — фигура
     * превращения; шахматы передают её из текста (`e7 e8 ферзь`), уголки
     * оставляют null.
     */
    data class Success(
        val fromUser: Int,
        val toUser: Int,
        val promotion: com.ugolki.assistant.games.core.PieceType? = null,
    ) : ParseResult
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

    private val ALGEBRAIC = Regex("^([a-hа-зх])([1-8])$")
    private val ALGEBRAIC_OUT_OF_RANGE = Regex("^[a-hа-зх][0-9]+$")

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
        // Английские числительные: распознавание в английской локали.
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
        "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
    )

    private val TEENS = mapOf(
        "десять" to 10,
        "одиннадцать" to 11, "двенадцать" to 12, "тринадцать" to 13,
        "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16,
        "семнадцать" to 17, "восемнадцать" to 18,
        "девятнадцать" to 19,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
        "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )

    private val TENS = mapOf(
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40,
        "пятьдесят" to 50, "шестьдесят" to 60, "семьдесят" to 70,
        "восемьдесят" to 80, "девяносто" to 90,
        "twenty" to 20, "thirty" to 30, "forty" to 40,
        "fifty" to 50, "sixty" to 60, "seventy" to 70,
        "eighty" to 80, "ninety" to 90,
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

    /**
     * Названия столбцов, как их произносит TTS и как их могут повторить:
     * английские имена латинских букв русскими буквами плюс обычные
     * русские имена кириллических близнецов. Число — индекс столбца (a=0).
     */
    /** Доступен другим играм (шахматы/шашки) — та же озвучка столбцов. */
    internal val FILE_WORDS = mapOf(
        "эй" to 0, "а" to 0,
        "би" to 1, "бэ" to 1, "бе" to 1, "б" to 1,
        "си" to 2, "сэ" to 2, "цэ" to 2, "вэ" to 2,
        "ди" to 3, "дэ" to 3, "де" to 3, "гэ" to 3,
        "и" to 4, "е" to 4, "д" to 4,
        "эф" to 5, "еф" to 5,
        "джи" to 6, "же" to 6, "жэ" to 6,
        // Столбец h: русские и латинские варианты произношения. Распознаватель
        // выдаёт «аш», «хэ», «ха», «эйч» — или разбивает слово на «а» + «ш».
        "аш" to 7, "ха" to 7, "хэ" to 7, "хе" to 7, "зэ" to 7,
        "х" to 7, "ш" to 7, "эйч" to 7, "ашь" to 7, "h" to 7,
        "ash" to 7, "aitch" to 7,
        // Латинские буквы: английское распознавание называет их как есть.
        "a" to 0, "b" to 1, "c" to 2, "d" to 3,
        "e" to 4, "f" to 5, "g" to 6,
    )

    /**
     * Разбор произнесённой фразы: слушает всю речь и реагирует, только
     * когда во фразе есть квадрат «откуда» и квадрат «куда» подряд.
     * Квадрат — это буква и цифра (`б2`, `бэ два`, `би 2`) или две цифры
     * внутри числовой формы (`6 1`, `61`, `шестьдесят один`). Остальные
     * слова (обращения, паразиты, союзы) игнорируются. Если квадратов
     * больше двух, берутся первые два.
     */
    fun parseSpoken(input: String): ParseResult {
        val normalized = normalize(input)
        if (normalized.isBlank()) return ParseResult.Failure(ParseError.EMPTY)

        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        val squares = mutableListOf<Int>()
        val digitBuffer = StringBuilder()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]

            // Квадрат одним куском: «б2», «аш2», «хэ4». Распознаватель то
            // ставит пробел, то нет — понимаем оба варианта.
            val glued = gluedSquare(token)
            if (glued != null) {
                squares += glued
                index++
                continue
            }

            val file = FILE_WORDS[token]
            if (file != null && index + 1 < tokens.size) {
                val rank = rankFromToken(tokens[index + 1])
                if (rank != null) {
                    squares += rankFileSquare(rank, file)
                    index += 2
                    continue
                }
            }

            // Числовая форма: копим цифры, на каждых четырёх — два квадрата.
            val number = wordToNumber(token)
            if (number != null) {
                if (number in 20..90 && number % 10 == 0 && index + 1 < tokens.size) {
                    val unit = wordToNumber(tokens[index + 1])
                    if (unit != null && unit in 1..9) {
                        digitBuffer.append(number + unit)
                        index += 2
                        flushDigitBuffer(digitBuffer, squares)
                        continue
                    }
                }
                digitBuffer.append(number)
                index++
                flushDigitBuffer(digitBuffer, squares)
                continue
            }
            if (token.all { it in '0'..'9' }) {
                digitBuffer.append(token)
                index++
                flushDigitBuffer(digitBuffer, squares)
                continue
            }

            index++
        }

        flushDigitBuffer(digitBuffer, squares)

        if (squares.size < 2) return ParseResult.Failure(ParseError.UNKNOWN_TOKEN)
        return ParseResult.Success(squares[0], squares[1])
    }

    private fun rankFromToken(token: String): Int? {
        if (token.length == 1 && token[0] in '1'..'8') return token[0] - '1'
        val number = wordToNumber(token) ?: return null
        return if (number in 1..8) number - 1 else null
    }

    private fun rankFileSquare(rank: Int, file: Int): Int = rank * 8 + file

    /**
     * Квадрат из слитного токена: «b2», «аш2», «хэ4». Префикс — буква или
     * слово-имя столбца, суффикс — цифра ряда. Распознаватель то ставит
     * пробел между ними, то нет.
     */
    internal fun gluedSquare(token: String): Int? {
        val rankChar = token.lastOrNull() ?: return null
        if (rankChar !in '1'..'8') return null
        val prefix = token.dropLast(1)
        val file = FILE_WORDS[prefix]
            ?: prefix.singleOrNull()?.let { fileIndex(it).takeIf { index -> index >= 0 } }
            ?: return null
        return (rankChar - '1') * 8 + file
    }

    /**
     * Первые четыре накопленные цифры превращаются в два квадрата числовой
     * формы и буфер очищается от них. Цифры вне 1..8 — шум, они выбрасываются.
     */
    private fun flushDigitBuffer(digitBuffer: StringBuilder, squares: MutableList<Int>) {
        if (digitBuffer.length < 4) return
        val values = digitBuffer.take(4).map { it - '0' }
        digitBuffer.delete(0, 4)
        if (values.any { it !in 1..8 }) return
        squares += (values[0] - 1) * 8 + (values[1] - 1)
        squares += (values[2] - 1) * 8 + (values[3] - 1)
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
        'ц' -> 2
        'г' -> 3
        'д' -> 4
        'е' -> 5
        'ж' -> 6
        'з' -> 7
        'х' -> 7
        else -> -1
    }
}
