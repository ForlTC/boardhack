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
    private val menCounts: IntArray,
    val targetDistance: Array<IntArray>,
    val cornerDistance: Array<IntArray>,
    /** Максимальная глубина внутри цели; используется оценкой. */
    val maxCornerDistance: Int,
    /**
     * Идентификатор расстановки для сохранения и восстановления партии
     * ("standard", "3x4", "4x4", "triangle", [CUSTOM_ID] для произвольных зон).
     */
    val id: String,
) {

    init {
        require(homes.size == 2 && targets.size == 2)
        require(menCounts.size == 2)
        for (side in 0..1) {
            require(homes[side].isNotEmpty()) { "home of side $side is empty" }
            require(targets[side].isNotEmpty()) { "target of side $side is empty" }
            require(menCounts[side] > 0) { "men count of side $side must be positive" }
            require(menCounts[side] <= homes[side].size) {
                "menCount=${menCounts[side]} does not fit the home of side $side"
            }
        }
    }

    fun home(side: Int): IntArray = homes[side]

    fun target(side: Int): IntArray = targets[side]

    /** Количество шашек стороны в стартовой расстановке. */
    fun menCount(side: Int): Int = menCounts[side]

    /** Стандартная расстановка: 9 шашек в каждом углу 3x3. */
    fun initialBoard(): Board = Board.empty().apply { reset(this@GameRules) }

    companion object {
        /** ID произвольной расстановки из редактора позиции. */
        const val CUSTOM_ID = "custom-editor"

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
        ): GameRules = fromZones(
            whiteHome = whiteHome,
            blackHome = blackHome,
            whiteTarget = blackHome,
            blackTarget = whiteHome,
            whiteMen = menPerSide,
            blackMen = menPerSide,
            id = id,
        )

        /**
         * Правила с независимо заданными домами и целями. Нужны редактору:
         * цель стороны может не совпадать с домом противника, если позиция
         * несимметрична.
         */
        fun fromZones(
            whiteHome: IntArray,
            blackHome: IntArray,
            whiteTarget: IntArray,
            blackTarget: IntArray,
            whiteMen: Int = whiteHome.size,
            blackMen: Int = blackHome.size,
            id: String = "custom",
        ): GameRules {
            val homes = arrayOf(whiteHome.copyOf(), blackHome.copyOf())
            val targets = arrayOf(whiteTarget.copyOf(), blackTarget.copyOf())

            for (side in 0..1) {
                validateZone("home of side $side", homes[side])
                validateZone("target of side $side", targets[side])
            }

            for (sq in homes[WHITE]) {
                require(sq !in homes[BLACK]) { "square $sq belongs to both homes" }
            }
            for (sq in targets[WHITE]) {
                require(sq !in targets[BLACK]) { "square $sq belongs to both targets" }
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
                menCounts = intArrayOf(whiteMen, blackMen),
                targetDistance = targetDistance,
                cornerDistance = cornerDistance,
                maxCornerDistance = maxCornerDistance,
                id = id,
            )
        }

        /**
         * Правила прямо из расстановки: дом стороны — клетки, где стоят её
         * шашки, а цель — зеркало этого дома в противоположной половине.
         * Именно это правило использует редактор позиции.
         */
        fun customFromBoard(board: Board, id: String = CUSTOM_ID): GameRules {
            val whiteHome = (0 until TOTAL_SQUARES)
                .filter { board.get(it) == WHITE_MAN }
                .toIntArray()
            val blackHome = (0 until TOTAL_SQUARES)
                .filter { board.get(it) == BLACK_MAN }
                .toIntArray()

            return fromZones(
                whiteHome = whiteHome,
                blackHome = blackHome,
                whiteTarget = whiteHome.map { turned(it) }.toIntArray(),
                blackTarget = blackHome.map { turned(it) }.toIntArray(),
                whiteMen = whiteHome.size,
                blackMen = blackHome.size,
                id = id,
            )
        }

        private fun validateZone(name: String, zone: IntArray) {
            require(zone.isNotEmpty()) { "$name is empty" }
            val seen = BooleanArray(TOTAL_SQUARES)
            for (sq in zone) {
                require(sq in 0 until TOTAL_SQUARES) { "square $sq in $name is off the board" }
                require(!seen[sq]) { "duplicate square $sq in $name" }
                seen[sq] = true
            }
        }
    }
}
