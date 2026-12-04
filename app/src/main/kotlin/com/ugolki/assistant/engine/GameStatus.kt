package com.ugolki.assistant.engine

const val ONGOING = 0
const val WHITE_WINS = 1
const val BLACK_WINS = 2
const val DRAW = 3

/**
 * Статус партии. По решению владельца лимиты ходов (правило 40 ходов и
 * подсчёт на 160-м полуходе) убраны: партия заканчивается только тогда,
 * когда сторона довела все шашки в цель. «Одно ответное действие» после
 * заполнения цели белыми сохранено.
 */
object GameStatus {

    /**
     * Статус позиции перед ходом [sideToMove] после [plyCount] полуходов.
     * Дома и цели берутся из [rules], поэтому правило работает и с
     * нестандартными зонами.
     */
    fun checkStatus(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        rules: GameRules = GameRules.STANDARD,
    ): Int {
        val whiteCount = board.countMan(WHITE_MAN)
        val blackCount = board.countMan(BLACK_MAN)
        val whiteInGoal = board.countMenOn(rules.target(WHITE), WHITE_MAN)
        val blackInGoal = board.countMenOn(rules.target(BLACK), BLACK_MAN)

        // Победа: все свои шашки в целевых клетках (дом противника).
        val whiteFinished = whiteCount > 0 && whiteInGoal == whiteCount
        val blackFinished = blackCount > 0 && blackInGoal == blackCount

        if (whiteFinished && blackFinished) return DRAW
        if (blackFinished) return BLACK_WINS
        // Белые ходят первыми, поэтому чёрные получают один ответный ход.
        if (whiteFinished && sideToMove == WHITE) return WHITE_WINS

        return ONGOING
    }
}
