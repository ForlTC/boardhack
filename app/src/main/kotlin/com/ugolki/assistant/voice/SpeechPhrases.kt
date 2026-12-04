package com.ugolki.assistant.voice

/**
 * Голосовые реплики приложения. Пользователь может изменить каждую
 * в настройках; пустая реплика не произносится. Шаблон [MOVE_TOKEN]
 * заменяется на озвученное имя хода («би два — ди четыре»).
 */
data class SpeechPhrases(
    /** Вопрос в слепом режиме при входе. */
    val askFrom: String = "Откуда",
    /** Переход к координатам «куда». */
    val askTo: String = "Куда",
    /** Ход применён. */
    val moveApplied: String = "Ход {ход} применён.",
    /** Ход откатан (отмена ввода/хода). */
    val moveCancelled: String = "Ход {ход} отменён.",
    /** Вопрос в режиме подтверждения. */
    val askApply: String = "Применить ход {ход}?",
    /** Нелегальный или чужой ход. */
    val moveImpossible: String = "Этот ход невозможен.",
    /** Незавершённый ввод сброшен. */
    val inputInterrupted: String = "Ввод прерван.",
    /** Партия завершилась. */
    val gameOver: String = "Партия закончена.",
    /** Отменять нечего. */
    val nothingToCancel: String = "Отменять нечего",
    /** Повтор без сделанного хода. */
    val noMoveToRepeat: String = "Хода для повтора ещё не было",
    /** Пользовательские команды для букв столбцов (a–h): слово → буква. */
    val letterCommands: Map<String, String> = emptyMap(),
    /** Пользовательские команды для цифр рядов (1–8): слово → цифра. */
    val digitCommands: Map<String, String> = emptyMap(),
) {
    companion object {
        const val MOVE_TOKEN = "{ход}"
    }
}
