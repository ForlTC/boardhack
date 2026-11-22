package com.ugolki.assistant.engine

/**
 * Правила расстановки: дома сторон, цели и таблицы расстояний.
 *
 * Движок исторически был жёстко привязан к двум углам 3x3. Теперь зоны
 * задаются здесь, поэтому движок умеет играть и 3x4, и 4x4, и треугольник,
 * не меняя генератор ходов и поиск. Координаты остаются каноническими:
 * белые идут из своего дома в дом чёрных и наоборот.
 *
 * [targetDistance] и [cornerDistance] индексируются как `[side][sq]`.
 * `targetDistance` — манхэттенское расстояние до ближайшей клетки цели (0
 * внутри цели). `cornerDistance` — расстояние до дальнего угла цели, но
 * только для клеток внутри цели; в остальных клетках 0.
 */
class GameRules private constructor(
    private val homes: Array<IntArray>,
    private val targets: Array<IntArray>,
    val menPerSide: Int,
    val targetDistance: Array<IntArray>,
    val cornerDistance: Array<IntArray>,
    /** Максимальная глубина внутри цели; используется оценкой. */
    val maxCornerDistance: Int,
    /**
     * Идентификатор расстановки для сохранения и восстановления партии
     * ("standard", "3x4", "4x4", "triangle", "custom" для произвольных зон).
     */
    val id: String,
) {

    init {
        require(homes.size == 2 && targets.size == 2)
        require(menPerSide > 0) { "menPerSide must be positive" }
        for (side in 0..1) {
            require(homes[side].isNotEmpty()) { "home of side $side is empty" }
            require(targets[side].isNotEmpty()) { "target of side $side is empty" }
            require(menPerSide <= homes[side].size) {
                "menPerSide=$menPerSide does not fit the home of side $side"
            }
        }
    }

    fun home(side: Int): IntArray = homes[side]

    fun target(side: Int): IntArray = targets[side]

    /** Стандартная расстановка: 9 шашек в каждом углу 3x3. */
    fun initialBoard(): Board = Board.empty().apply { reset(this@GameRules) }

    companion object {
        /** Стандартные уголки: белые a1-c3, чёрные f6-h8, по 9 шашек. */
        val STANDARD: GameRules = fromHomes(WHITE_HOME, BLACK_HOME, id = "standard")

        /**
         * Правила из двух домов. Цель каждой стороны — дом противника;
         * количество шашек по умолчанию равно размеру меньшего дома.
         */
        fun fromHomes(
            whiteHome: IntArray,
            blackHome: IntArray,
            menPerSide: Int = minOf(whiteHome.size, blackHome.size),
            id: String = "custom",
        ): GameRules {
            val homes = arrayOf(whiteHome.copyOf(), blackHome.copyOf())
            val targets = arrayOf(homes[BLACK].copyOf(), homes[WHITE].copyOf())

            for (side in 0..1) {
                val seen = BooleanArray(TOTAL_SQUARES)
                for (sq in homes[side]) {
                    require(sq in 0 until TOTAL_SQUARES) { "square $sq is off the board" }
                    require(!seen[sq]) { "duplicate square $sq in home of side $side" }
                    seen[sq] = true
                }
            }
            for (sq in homes[WHITE]) {
                require(sq !in homes[BLACK]) { "square $sq belongs to both homes" }
            }

            val targetDistance = Array(2) { side ->
                IntArray(TOTAL_SQUARES) { sq ->
                    targets[side].minOf { manhattan(sq, it) }
                }
            }

            var maxCornerDistance = 0
            val cornerDistance = Array(2) { side ->
                val anchor = homes[side].minOrNull()!!
                val farCorner = targets[side].maxByOrNull { manhattan(it, anchor) }!!
                IntArray(TOTAL_SQUARES) { sq ->
                    if (sq in targets[side]) {
                        val distance = manhattan(sq, farCorner)
                        if (distance > maxCornerDistance) maxCornerDistance = distance
                        distance
                    } else {
                        0
                    }
                }
            }

            return GameRules(
                homes = homes,
                targets = targets,
                menPerSide = menPerSide,
                targetDistance = targetDistance,
                cornerDistance = cornerDistance,
                maxCornerDistance = maxCornerDistance,
                id = id,
            )
        }
    }
}
