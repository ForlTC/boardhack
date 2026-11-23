package com.ugolki.assistant.engine

/**
 * Оценка позиции по эталону damka/src/corners/eval.ts.
 *
 * Стоимость шашки — сколько ей осталось идти до цели плюс глубина внутри
 * цели. Дополнительно учитывается «отстающая» шашка и темп.
 * Меньшая суммарная стоимость означает более выгодную позицию.
 *
 * Таблицы стоимостей строятся из [GameRules], поэтому оценка работает с
 * любыми домами и целями, а не только со стандартными 3x3.
 */
class Evaluator(
    private val stepWeight: Int = 100,
    private val insideWeight: Int = 20,
    private val stragglerPercent: Int = 50,
    private val tempoBonus: Int = 5,
    val rules: GameRules = GameRules.STANDARD,
) {
    private val deepestInsideCost: Int = insideWeight * rules.maxCornerDistance

    /** `cost[side][sq]`: сколько шашке стороны стоит стоять на клетке. */
    private val cost: Array<IntArray> = Array(2) { side ->
        IntArray(TOTAL_SQUARES) { sq ->
            val outside = rules.targetDistance[side][sq]
            if (outside == 0) {
                insideWeight * rules.cornerDistance[side][sq]
            } else {
                outside * stepWeight + deepestInsideCost
            }
        }
    }

    fun costOf(side: Int, sq: Int): Int = cost[side][sq]

    /** Сколько стоимости шашка сбрасывает ходом from -> to. */
    fun moveGain(side: Int, from: Int, to: Int): Int =
        cost[side][from] - cost[side][to]

    /**
     * Оценка позиции с точки зрения sideToMove (negamax).
     */
    fun evaluate(board: Board, sideToMove: Int): Int {
        var whiteTotalCost = 0
        var whiteMaxCost = 0
        var blackTotalCost = 0
        var blackMaxCost = 0

        // Сколько клеток цели Occupied своими шашками — бонус заполняет все клетки.
        var whiteOccupiedTarget = 0
        var blackOccupiedTarget = 0

        for (sq in 0 until TOTAL_SQUARES) {
            when (board.get(sq)) {
                WHITE_MAN -> {
                    val value = cost[WHITE][sq]
                    whiteTotalCost += value
                    if (value > whiteMaxCost) whiteMaxCost = value
                    if (rules.target(WHITE).contains(sq)) whiteOccupiedTarget++
                }
                BLACK_MAN -> {
                    val value = cost[BLACK][sq]
                    blackTotalCost += value
                    if (value > blackMaxCost) blackMaxCost = value
                    if (rules.target(BLACK).contains(sq)) blackOccupiedTarget++
                }
            }
        }

        // Бонус за каждую Occupied целевую клетку — заставляет движок заполнять
        // все клетки дома противника, а не бросать одну шашку водить туда-сюда.
        val targetFillBonus = 500
        val whiteBonus = whiteOccupiedTarget * targetFillBonus
        val blackBonus = blackOccupiedTarget * targetFillBonus

        // Отстающая шашка: разница самых дорогих шашек сторон.
        val straggler = (blackMaxCost - whiteMaxCost) * stragglerPercent / 100
        val score = blackTotalCost - whiteTotalCost + straggler - blackBonus + whiteBonus
        return (if (sideToMove == WHITE) score else -score) + tempoBonus
    }
}
