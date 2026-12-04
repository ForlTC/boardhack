package com.ugolki.assistant.voice

/**
 * Сопоставление распознанной фразы с пользовательской голосовой командой.
 *
 * Распознаватель возвращает несколько вариантов, часто с пунктуацией,
 * лишними пробелами и заменой «ё» на «е». Поэтому обе строки приводятся
 * к одному виду, после чего проверяется вхождение команды.
 */
object VoiceCommandMatcher {

    fun matches(results: List<String>, command: String): Boolean {
        val normalizedCommand = normalize(command)
        if (normalizedCommand.isEmpty()) return false
        return results.any { normalize(it).contains(normalizedCommand) }
    }

    fun normalize(text: String): String = text
        .lowercase()
        .replace('ё', 'е')
        .replace(Regex("[^a-zа-я0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
}
