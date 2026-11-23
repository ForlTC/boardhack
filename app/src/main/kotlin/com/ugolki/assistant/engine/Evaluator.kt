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
     *
     * Цель движка — Occupied ВСЕ клетки целевой зоны (дом противника).
     * Оценка składaется из:
     *  - стоимости шашек (расстояние до цели + глубина внутри цели)
     *  - бонуса за каждую Occupied целевую клетку (п強ный стимул заполнять все клетки)
     *  - штрафа за пустые клетки цели (когда есть шашки вне цели, которые могут туда пойти)
     *  - отстающей шашки и темп-бонуса.
     */
    fun evaluate(board: Board, sideToMove: Int): Int {
        var whiteTotalCost = 0
        var whiteMaxCost = 0
        var blackTotalCost = 0
        var blackMaxCost = 0
        var whiteCount = 0
        var blackCount = 0

        // Сколько клеток цели Occupied своими шашками.
        var whiteOccupiedTarget = 0
        var blackOccupiedTarget = 0

        for (sq in 0 until TOTAL_SQUARES) {
            when (board.get(sq)) {
                WHITE_MAN -> {
                    whiteCount++
                    val value = cost[WHITE][sq]
                    whiteTotalCost += value
                    if (value > whiteMaxCost) whiteMaxCost = value
                    if (rules.target(WHITE).contains(sq)) whiteOccupiedTarget++
                }
                BLACK_MAN -> {
                    blackCount++
                    val value = cost[BLACK][sq]
                    blackTotalCost += value
                    if (value > blackMaxCost) blackMaxCost = value
                    if (rules.target(BLACK).contains(sq)) blackOccupiedTarget++
                }
            }
        }

        val whiteTargetSize = rules.target(WHITE).size
        val blackTargetSize = rules.target(BLACK).size

        // Бонус за каждую Occupied целевую клетку — главный стимул заполнять всю зону.
        val targetFillBonus = 1000
        val whiteBonus = whiteOccupiedTarget * targetFillBonus
        val blackBonus = blackOccupiedTarget * targetFillBonus

        // Штраф за пустые клетки цели: если в цели есть свободные клетки, но есть
        // свои шашки вне цели — движок должен их туда вести.
        val whiteEmptyTargetCells = (whiteTargetSize - whiteOccupiedTarget).coerceAtLeast(0)
        val blackEmptyTargetCells = (blackTargetSize - blackOccupiedTarget).coerceAtLeast(0)
        val whiteOutsideTarget = whiteCount - whiteOccupiedTarget
        val blackOutsideTarget = blackCount - blackOccupiedTarget
        val whiteEmptyPenalty = if (whiteEmptyTargetCells > 0 && whiteOutsideTarget > 0)
            whiteEmptyTargetCells * 200 else 0
        val blackEmptyPenalty = if (blackEmptyTargetCells > 0 && blackOutsideTarget > 0)
            blackEmptyTargetCells * 200 else 0

        // Отстающая шашка: разница самых дорогих шашек сторон.
        val straggler = (blackMaxCost - whiteMaxCost) * stragglerPercent / 100
        val score = blackTotalCost - whiteTotalCost + straggler -
            blackBonus + whiteBonus -
            blackEmptyPenalty + whiteEmptyPenalty
        return (if (sideToMove == WHITE) score else -score) + tempoBonus
    }
}
