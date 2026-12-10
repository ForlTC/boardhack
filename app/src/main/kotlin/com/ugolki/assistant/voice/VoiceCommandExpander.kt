package com.ugolki.assistant.voice

import com.ugolki.assistant.i18n.AppLanguage

/**
 * Подстановка пользовательских команд букв и цифр в распознанную фразу.
 *
 * Поля в настройках («Буква a», «Цифра 2») — те же пользовательские
 * команды, что и «отмена»/«повторить»: приложение обязано понимать их в
 * речи. Здесь фраза приводится к общему виду (как [VoiceCommandMatcher]),
 * после чего каждое слово-команда заменяется на каноническое имя
 * столбца или ряда: «эй», «би», «си», «ди», «и», «эф», «джи», «аш» и
 * «один»…«восемь». Эти имена знают парсеры всех трёх игр (уголки, шахматы,
 * шашки), поэтому одна подстановка работает везде.
 *
 * Исходные строки возвращаются вместе с раскрытыми: если команда не
 * подошла, разбор фразы идёт как обычно.
 */
object VoiceCommandExpander {

    /** Каноническое имя столбца, которое понимают парсеры координат. */
    val FILE_WORDS: Map<String, String> = mapOf(
        "a" to "эй",
        "b" to "би",
        "c" to "си",
        "d" to "ди",
        "e" to "и",
        "f" to "эф",
        "g" to "джи",
        "h" to "аш",
    )

    /** Каноническое имя ряда. */
    val RANK_WORDS: Map<String, String> = mapOf(
        "1" to "один",
        "2" to "два",
        "3" to "три",
        "4" to "четыре",
        "5" to "пять",
        "6" to "шесть",
        "7" to "семь",
        "8" to "восемь",
    )

    /** Английские канонические имена: буквы и числительные как есть. */
    private val FILE_WORDS_EN: Map<String, String> =
        ('a'..'h').associate { it.toString() to it.toString() }

    private val RANK_WORDS_EN: Map<String, String> = mapOf(
        "1" to "one",
        "2" to "two",
        "3" to "three",
        "4" to "four",
        "5" to "five",
        "6" to "six",
        "7" to "seven",
        "8" to "eight",
    )

    fun fileWords(language: AppLanguage): Map<String, String> =
        if (language == AppLanguage.EN) FILE_WORDS_EN else FILE_WORDS

    fun rankWords(language: AppLanguage): Map<String, String> =
        if (language == AppLanguage.EN) RANK_WORDS_EN else RANK_WORDS

    /**
     * Раскрывает пользовательские команды в каждой распознанной фразе.
     * Результат — исходные фразы плюс раскрытые варианты.
     */
    fun expand(
        results: List<String>,
        phrases: SpeechPhrases,
        language: AppLanguage = AppLanguage.RU,
    ): List<String> {
        val commands = commands(phrases, language)
        if (commands.isEmpty()) return results

        val out = LinkedHashSet<String>()
        out += results
        results.forEach { phrase ->
            val tokens = VoiceCommandMatcher.normalize(phrase)
                .split(' ')
                .filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return@forEach
            val replaced = ArrayList<String>(tokens.size)
            var index = 0
            while (index < tokens.size) {
                val match = matchCommand(tokens, index, commands)
                if (match != null) {
                    replaced += match.second
                    index += match.first
                } else {
                    replaced += tokens[index]
                    index++
                }
            }
            if (replaced != tokens) out += replaced.joinToString(" ")
        }
        return out.toList()
    }

    /**
     * Все непустые команды: (нормализованная команда, чем заменить). Сортировка
     * по количеству слов — длинная команда имеет приоритет над короткой,
     * иначе «бэ два» съелось бы как «бэ».
     */
    private fun commands(
        phrases: SpeechPhrases,
        language: AppLanguage,
    ): List<Pair<List<String>, String>> {
        val fileWords = fileWords(language)
        val rankWords = rankWords(language)
        val raw = ArrayList<Pair<String, String>>()
        phrases.letterCommands.forEach { (key, value) ->
            if (key in fileWords && value.isNotBlank()) {
                raw += VoiceCommandMatcher.normalize(value) to fileWords.getValue(key)
            }
        }
        phrases.digitCommands.forEach { (key, value) ->
            if (key in rankWords && value.isNotBlank()) {
                raw += VoiceCommandMatcher.normalize(value) to rankWords.getValue(key)
            }
        }
        return raw
            .filter { it.first.isNotBlank() }
            .map { it.first.split(' ').filter { word -> word.isNotEmpty() } to it.second }
            .sortedByDescending { it.first.size }
    }

    /** Первая команда, которая стоит в фразе на позиции [at]. */
    private fun matchCommand(
        tokens: List<String>,
        at: Int,
        commands: List<Pair<List<String>, String>>,
    ): Pair<Int, String>? {
        commands.forEach { (words, replacement) ->
            if (at + words.size > tokens.size) return@forEach
            val matched = words.indices.all { i ->
                wordMatches(tokens[at + i], words[i])
            }
            if (matched) return words.size to replacement
        }
        return null
    }

    /**
     * Слово фразы считается командой, если оно равно ей или отличается
     * только падежом/окончанием. Чтобы короткая команда не съела лишнее
     * («си» — не «синий»), неполное совпадение допускается только от
     * четырёх букв и при разнице длины не больше двух символов.
     */
    private fun wordMatches(token: String, word: String): Boolean {
        if (token == word) return true
        if (word.length < 4) return false
        if (Math.abs(token.length - word.length) > 2) return false
        var common = 0
        while (common < token.length && common < word.length &&
            token[common] == word[common]
        ) {
            common++
        }
        return common >= 4
    }
}