package com.ugolki.assistant.game

import com.ugolki.assistant.engine.Move

/**
 * Результат проверки распознанного пользователем варианта хода.
 */
sealed interface MoveCandidate {
    /** Один однозначный легальный ход, готов к применению. */
    data class Applied(val move: Move) : MoveCandidate
    /** Несколько легальных ходов подходят — нужна уточняющая информация. */
    data class Ambiguous(val moves: List<Move>) : MoveCandidate
    /** Ни один вариант не сходится с легальными ходами. */
    data object NotUnderstood : MoveCandidate
}

/**
 * Превращает распознанную строку в список кандидатов-ходов и проверяет
 * их легальность через [GameSession.legalMoves]. Не модифицирует сессию.
 */
object MoveCandidates {

    /**
     * Для каждой строки из [recognized] вытаскивает ход разговорным разбором
     * [MoveParser.parseSpoken] — во фразе могут быть лишние слова. Собирает
     * все уникальные легальные ходы. Если ровно один — [Applied], если
     * несколько — [Ambiguous], если ни одного — [NotUnderstood].
     */
    fun candidatesFor(session: GameSession, recognized: List<String>): MoveCandidate {
        val legal = session.legalMoves()
        if (legal.isEmpty()) return MoveCandidate.NotUnderstood

        val found = mutableSetOf<Move>()
        for (text in recognized) {
            val parsed = MoveParser.parseSpoken(text)
            when (parsed) {
                is ParseResult.Success -> {
                    val fromEngine = session.seat.toEngine(parsed.fromUser)
                    val toEngine = session.seat.toEngine(parsed.toUser)
                    for (move in legal) {
                        if (move.from == fromEngine && move.to == toEngine) {
                            found += move
                        }
                    }
                }
                is ParseResult.Failure -> { /* пропускаем */ }
            }
        }

        return when {
            found.size == 1 -> MoveCandidate.Applied(found.first())
            found.size >= 2 -> MoveCandidate.Ambiguous(found.toList())
            else -> MoveCandidate.NotUnderstood
        }
    }
}
