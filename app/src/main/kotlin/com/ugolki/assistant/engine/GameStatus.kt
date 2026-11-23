package com.ugolki.assistant.engine

const val ONGOING = 0
const val WHITE_WINS = 1
const val BLACK_WINS = 2
const val DRAW = 3

const val HOME_PLIES = 80   // 40 ходов каждого игрока
const val LIMIT_PLIES = 160 // 80 ходов каждого игрока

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

        // Все клетки цели Occupied своими шашками — полная победа.
        // Если шашек меньше чем клеток в цели, считаем что все свои шашки в цели.
        val whiteTargetSize = rules.target(WHITE).size
        val blackTargetSize = rules.target(BLACK).size
        val whiteAllCellsFilled = whiteInGoal == whiteTargetSize
        val blackAllCellsFilled = blackInGoal == blackTargetSize
        val whiteFinished = whiteCount > 0 && (whiteAllCellsFilled || whiteInGoal == whiteCount)
        val blackFinished = blackCount > 0 && (blackAllCellsFilled || blackInGoal == blackCount)

        if (whiteFinished && blackFinished) return DRAW
        if (blackFinished) return BLACK_WINS
        // Белые ходят первыми, поэтому чёрные получают один ответный ход.
        if (whiteFinished && sideToMove == WHITE) return WHITE_WINS

        // Правило 40 ходов (80 полуходов): кто не вывел шашки из дома или вернулся — проигрывает.
        if (plyCount >= HOME_PLIES) {
            val whiteStillAtHome = board.countMenOn(rules.home(WHITE), WHITE_MAN) > 0
            val blackStillAtHome = board.countMenOn(rules.home(BLACK), BLACK_MAN) > 0

            if (whiteStillAtHome && blackStillAtHome) return DRAW
            if (whiteStillAtHome) return BLACK_WINS
            if (blackStillAtHome) return WHITE_WINS
        }

        // Предел партии (160 полуходов): побеждает тот, у кого больше шашек в цели.
        if (plyCount >= LIMIT_PLIES) {
            return when {
                whiteInGoal > blackInGoal -> WHITE_WINS
                blackInGoal > whiteInGoal -> BLACK_WINS
                else -> DRAW
            }
        }

        return ONGOING
    }
}
