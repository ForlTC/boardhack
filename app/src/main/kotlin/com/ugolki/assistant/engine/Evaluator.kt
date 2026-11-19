package com.ugolki.assistant.engine

/**
 * Оценка позиции по эталону damka/src/corners/eval.ts.
 *
 * Стоимость шашки — сколько ей осталось идти до цели плюс глубина внутри
 * цели. Дополнительно учитывается «отстающая» шашка и темп.
 * Меньшая суммарная стоимость означает более выгодную позицию.
 */
class Evaluator(
    private val stepWeight: Int = 100,
    private val insideWeight: Int = 20,
    private val stragglerPercent: Int = 50,
    private val tempoBonus: Int = 5
) {
    private val deepestInsideCost: Int = insideWeight * 2 * (HOME_SIZE - 1)

    // Таблица стоимости клетки для белых; для чёрных — через поворот доски.
    private val whiteCost = IntArray(TOTAL_SQUARES) { sq ->
        val targetDistance = TARGET_DISTANCE[sq]
        if (targetDistance > 0) {
            targetDistance * stepWeight + deepestInsideCost
        } else {
            CORNER_DISTANCE[sq] * insideWeight
        }
    }

    private val blackCost = IntArray(TOTAL_SQUARES) { sq ->
        whiteCost[turned(sq)]
    }

    /**
     * Оценка позиции с точки зрения sideToMove (negamax).
     */
    fun evaluate(board: Board, sideToMove: Int): Int {
        var whiteTotalCost = 0
        var whiteMaxCost = 0
        var blackTotalCost = 0
        var blackMaxCost = 0

        for (sq in 0 until TOTAL_SQUARES) {
            when (board.get(sq)) {
                WHITE_MAN -> {
                    val cost = whiteCost[sq]
                    whiteTotalCost += cost
                    if (cost > whiteMaxCost) whiteMaxCost = cost
                }
                BLACK_MAN -> {
                    val cost = blackCost[sq]
                    blackTotalCost += cost
                    if (cost > blackMaxCost) blackMaxCost = cost
                }
            }
        }

        // Отстающая шашка: разница самых дорогих шашек сторон.
        val straggler = (blackMaxCost - whiteMaxCost) * stragglerPercent / 100
        val score = blackTotalCost - whiteTotalCost + straggler
        return (if (sideToMove == WHITE) score else -score) + tempoBonus
    }
}
