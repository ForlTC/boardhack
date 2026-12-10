package com.ugolki.assistant.voice

import com.ugolki.assistant.i18n.AppLanguage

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

        /** Тот же токен в английских репликах: {move}. */
        const val MOVE_TOKEN_EN = "{move}"

        /** Реплики по умолчанию для языка интерфейса. */
        fun defaults(language: AppLanguage): SpeechPhrases =
            when (language) {
                AppLanguage.RU -> SpeechPhrases()
                AppLanguage.EN -> SpeechPhrases(
                    askFrom = "From",
                    askTo = "To",
                    moveApplied = "Move $MOVE_TOKEN_EN applied.",
                    moveCancelled = "Move $MOVE_TOKEN_EN cancelled.",
                    askApply = "Apply move $MOVE_TOKEN_EN?",
                    moveImpossible = "That move is not possible.",
                    inputInterrupted = "Input interrupted.",
                    gameOver = "Game over.",
                    nothingToCancel = "Nothing to cancel",
                    noMoveToRepeat = "No move to repeat yet",
                )
            }
    }
}
