package com.ugolki.assistant.ui

import com.ugolki.assistant.games.core.PieceType

/**
 * Геометрия шахматных фигур: чистый Kotlin, без Android-импортов, поэтому
 * её проверяют `./gradlew test`.
 *
 * Каждая фигура задана в единичном квадрате 0..1 (x вправо, y вниз):
 * [PieceShape.loops] — замкнутые контуры (заливка + тонкая обводка каждого
 * контура), [PieceShape.details] — открытые линии-детали внутренностей
 * (прорезь митры, грива, дужки основания), которые рисуются только обводкой.
 *
 * Соглашения, по которым форма совпадает с образцом классического набора:
 *  - основание у всех фигур на 0.93, ширина плиты основания 0.47 клетки;
 *  - все шарики, лепестки и шипы стоят на фигуре вплотную — ни один
 *    элемент не висит отдельно от силуэта;
 *  - пешка, ладья, слон, ферзь и король симметричны относительно x=0.5
 *    (проверяет тест); конь смотрит влево;
 *  - высоты по верхней точке: король 0.13, ферзь 0.14, слон 0.12,
 *    конь 0.15, ладья 0.145, пешка 0.29.
 */

/** Один сегмент контура в единичном квадрате. */
sealed class PieceOp {

    data class Move(val x: Float, val y: Float) : PieceOp()

    data class Line(val x: Float, val y: Float) : PieceOp()

    data class Cubic(
        val c1x: Float, val c1y: Float,
        val c2x: Float, val c2y: Float,
        val x: Float, val y: Float,
    ) : PieceOp()

    /** Окружность отдельным контуром: центр и радиус. */
    data class Ball(val cx: Float, val cy: Float, val r: Float) : PieceOp()

    data object Close : PieceOp()

    /** Отражение относительно вертикальной оси — для тестов симметрии. */
    fun mirrored(): PieceOp = when (this) {
        is Move -> Move(1f - x, y)
        is Line -> Line(1f - x, y)
        is Cubic -> Cubic(1f - c1x, c1y, 1f - c2x, c2y, 1f - x, y)
        is Ball -> Ball(1f - cx, cy, r)
        is Close -> this
    }
}

/** Замкнутые контуры фигуры и внутренние линии-детали. */
class PieceShape(
    val loops: List<List<PieceOp>>,
    val details: List<List<PieceOp>> = emptyList(),
)

/** Небольшой строитель контура, чтобы геометрию было удобно читать. */
class PiecePathBuilder {
    private val ops = mutableListOf<PieceOp>()

    fun move(x: Float, y: Float) {
        ops += PieceOp.Move(x, y)
    }

    fun line(x: Float, y: Float) {
        ops += PieceOp.Line(x, y)
    }

    /** Кубическая кривая в точку (x, y) с двумя контрольными точками. */
    fun cubic(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) {
        ops += PieceOp.Cubic(c1x, c1y, c2x, c2y, x, y)
    }

    fun ball(cx: Float, cy: Float, r: Float) {
        ops += PieceOp.Ball(cx, cy, r)
    }

    fun close() {
        ops += PieceOp.Close
    }

    fun build(): List<PieceOp> = ops
}

/** Контур одного подпути: замыкается сам, кроме контура-окружности. */
internal fun loop(build: PiecePathBuilder.() -> Unit): List<PieceOp> =
    PiecePathBuilder().apply(build).build().let { ops ->
        // Окружность — сама по себе замкнутый контур, close() после неё
        // создала бы пустой подпуть.
        if (ops.lastOrNull() is PieceOp.Ball) ops else ops + PieceOp.Close
    }

/** Линия-деталь: без `close()`, рисуется только обводкой. */
internal fun detail(build: PiecePathBuilder.() -> Unit): List<PieceOp> =
    PiecePathBuilder().apply(build).build()

/** Все фигуры одного стиля: силуэт с деталями, единая обводка. */
internal object ChessPieceGeometry {

    // ── Пешка: шар, воротник-лента, короткое тело, две ступени основания. ────
    private val PAWN = PieceShape(
        loops = listOf(
            loop { ball(0.5f, 0.39f, 0.1f) },
            loop {
                move(0.355f, 0.478f)
                cubic(0.375f, 0.512f, 0.625f, 0.512f, 0.645f, 0.478f)
                cubic(0.66f, 0.5f, 0.66f, 0.516f, 0.655f, 0.556f)
                cubic(0.625f, 0.592f, 0.375f, 0.592f, 0.345f, 0.556f)
                cubic(0.34f, 0.516f, 0.34f, 0.5f, 0.355f, 0.478f)
            },
            loop {
                move(0.44f, 0.56f)
                cubic(0.408f, 0.64f, 0.352f, 0.73f, 0.356f, 0.8f)
                line(0.644f, 0.8f)
                cubic(0.648f, 0.73f, 0.592f, 0.64f, 0.56f, 0.56f)
                cubic(0.52f, 0.592f, 0.48f, 0.592f, 0.44f, 0.56f)
            },
            loop {
                move(0.356f, 0.8f)
                line(0.644f, 0.8f)
                line(0.7f, 0.868f)
                line(0.3f, 0.868f)
            },
            loop {
                move(0.3f, 0.868f)
                line(0.7f, 0.868f)
                line(0.735f, 0.93f)
                line(0.265f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.312f, 0.845f)
                line(0.688f, 0.845f)
            },
        ),
    )
    // ── Ладья: три симметричных зубца, скаты карниза, ствол, две ступени. ────
    private val ROOK = PieceShape(
        loops = listOf(
            loop {
                move(0.175f, 0.23f)
                line(0.175f, 0.145f)
                line(0.272f, 0.145f)
                line(0.272f, 0.195f)
                line(0.355f, 0.195f)
                line(0.355f, 0.145f)
                line(0.645f, 0.145f)
                line(0.645f, 0.195f)
                line(0.728f, 0.195f)
                line(0.728f, 0.145f)
                line(0.825f, 0.145f)
                line(0.825f, 0.23f)
                line(0.77f, 0.305f)
                line(0.23f, 0.305f)
            },
            loop {
                move(0.25f, 0.305f)
                line(0.75f, 0.305f)
                line(0.745f, 0.79f)
                line(0.255f, 0.79f)
            },
            loop {
                move(0.255f, 0.79f)
                line(0.745f, 0.79f)
                line(0.79f, 0.85f)
                line(0.21f, 0.85f)
            },
            loop {
                move(0.21f, 0.85f)
                line(0.79f, 0.85f)
                line(0.87f, 0.93f)
                line(0.13f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.258f, 0.345f)
                line(0.742f, 0.345f)
            },
        ),
    )
    // ── Слон: шарик, широкая митра с крестом, воротник, ступень с V-вырезом, плита. ────
    private val BISHOP = PieceShape(
        loops = listOf(
            loop {
                move(0.5f, 0.12f)
                cubic(0.545f, 0.135f, 0.575f, 0.185f, 0.602f, 0.248f)
                cubic(0.645f, 0.33f, 0.685f, 0.42f, 0.712f, 0.478f)
                cubic(0.735f, 0.522f, 0.728f, 0.556f, 0.672f, 0.59f)
                cubic(0.62f, 0.628f, 0.38f, 0.628f, 0.328f, 0.59f)
                cubic(0.272f, 0.556f, 0.265f, 0.522f, 0.288f, 0.478f)
                cubic(0.315f, 0.42f, 0.355f, 0.33f, 0.398f, 0.248f)
                cubic(0.455f, 0.135f, 0.425f, 0.185f, 0.5f, 0.12f)
            },
            loop {
                move(0.26f, 0.59f)
                line(0.74f, 0.59f)
                line(0.868f, 0.652f)
                line(0.132f, 0.652f)
            },
            loop {
                move(0.132f, 0.652f)
                line(0.868f, 0.652f)
                line(0.838f, 0.742f)
                line(0.5f, 0.706f)
                line(0.162f, 0.742f)
            },
            loop {
                move(0.388f, 0.742f)
                line(0.612f, 0.742f)
                line(0.76f, 0.842f)
                line(0.24f, 0.842f)
            },
            loop {
                move(0.24f, 0.842f)
                line(0.76f, 0.842f)
                line(0.89f, 0.93f)
                line(0.11f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.5f, 0.225f)
                line(0.5f, 0.455f)
            },
            detail {
                move(0.368f, 0.318f)
                line(0.632f, 0.318f)
            },
        ),
    )
    // ── Конь: морда слева, два уха, грива штрихами, плита. ────
    private val KNIGHT = PieceShape(
        loops = listOf(
            loop {
                move(0.14f, 0.44f)
                cubic(0.135f, 0.472f, 0.162f, 0.5f, 0.208f, 0.522f)
                cubic(0.258f, 0.546f, 0.302f, 0.562f, 0.332f, 0.59f)
                cubic(0.334f, 0.7f, 0.337f, 0.772f, 0.332f, 0.83f)
                line(0.692f, 0.83f)
                cubic(0.696f, 0.77f, 0.702f, 0.7f, 0.684f, 0.632f)
                cubic(0.662f, 0.522f, 0.612f, 0.43f, 0.578f, 0.332f)
                cubic(0.56f, 0.3f, 0.535f, 0.272f, 0.505f, 0.262f)
                line(0.437f, 0.168f)
                line(0.398f, 0.242f)
                line(0.352f, 0.152f)
                line(0.312f, 0.262f)
                cubic(0.372f, 0.3f, 0.3f, 0.33f, 0.252f, 0.372f)
                cubic(0.2f, 0.398f, 0.168f, 0.414f, 0.14f, 0.44f)
            },
            loop {
                move(0.33f, 0.83f)
                line(0.69f, 0.83f)
                line(0.725f, 0.93f)
                line(0.295f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.262f, 0.396f)
                line(0.318f, 0.396f)
            },
            detail {
                move(0.47f, 0.3f)
                line(0.565f, 0.325f)
            },
            detail {
                move(0.492f, 0.362f)
                line(0.588f, 0.385f)
            },
            detail {
                move(0.515f, 0.425f)
                line(0.61f, 0.445f)
            },
            detail {
                move(0.54f, 0.49f)
                line(0.632f, 0.505f)
            },
            detail {
                move(0.568f, 0.555f)
                line(0.66f, 0.568f)
            },
            detail {
                move(0.596f, 0.62f)
                line(0.686f, 0.63f)
            },
        ),
    )
    // ── Ферзь: три шипа с шарами, венец с телом, две ступени. ────
    private val QUEEN = PieceShape(
        loops = listOf(
            loop {
                move(0.09f, 0.34f)
                line(0.155f, 0.22f)
                line(0.22f, 0.34f)
            },
            loop { ball(0.12f, 0.275f, 0.065f) },
            loop {
                move(0.42f, 0.29f)
                line(0.5f, 0.15f)
                line(0.58f, 0.29f)
            },
            loop { ball(0.5f, 0.205f, 0.065f) },
            loop {
                move(0.78f, 0.34f)
                line(0.845f, 0.22f)
                line(0.91f, 0.34f)
            },
            loop { ball(0.88f, 0.275f, 0.065f) },
            loop {
                move(0.115f, 0.43f)
                cubic(0.08f, 0.4f, 0.072f, 0.36f, 0.09f, 0.34f)
                cubic(0.15f, 0.36f, 0.235f, 0.38f, 0.33f, 0.4f)
                line(0.42f, 0.4f)
                line(0.5f, 0.29f)
                line(0.58f, 0.4f)
                line(0.67f, 0.4f)
                cubic(0.765f, 0.38f, 0.85f, 0.36f, 0.91f, 0.34f)
                cubic(0.928f, 0.36f, 0.92f, 0.4f, 0.885f, 0.43f)
                cubic(0.87f, 0.52f, 0.85f, 0.63f, 0.82f, 0.74f)
                cubic(0.79f, 0.79f, 0.74f, 0.828f, 0.66f, 0.855f)
                line(0.34f, 0.855f)
                cubic(0.26f, 0.828f, 0.21f, 0.79f, 0.18f, 0.74f)
                cubic(0.15f, 0.63f, 0.13f, 0.52f, 0.115f, 0.43f)
            },
            loop {
                move(0.34f, 0.855f)
                line(0.66f, 0.855f)
                line(0.7f, 0.905f)
                line(0.3f, 0.905f)
            },
            loop {
                move(0.3f, 0.905f)
                line(0.7f, 0.905f)
                line(0.735f, 0.93f)
                line(0.265f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.358f, 0.906f)
                line(0.5f, 0.876f)
                line(0.642f, 0.906f)
            },
            detail {
                move(0.414f, 0.906f)
                line(0.5f, 0.89f)
                line(0.586f, 0.906f)
            },
        ),
    )
    // ── Король: шар на штоке, два лепестка короны, венец с телом, две ступени. ────
    private val KING = PieceShape(
        loops = listOf(
            loop {
                move(0.438f, 0.3f)
                cubic(0.438f, 0.262f, 0.464f, 0.238f, 0.5f, 0.232f)
                cubic(0.536f, 0.238f, 0.562f, 0.262f, 0.562f, 0.3f)
            },
            loop { ball(0.5f, 0.198f, 0.068f) },
            loop { ball(0.232f, 0.452f, 0.146f) },
            loop { ball(0.768f, 0.452f, 0.146f) },
            loop {
                move(0.12f, 0.56f)
                cubic(0.07f, 0.59f, 0.042f, 0.63f, 0.048f, 0.69f)
                cubic(0.058f, 0.75f, 0.11f, 0.812f, 0.23f, 0.858f)
                line(0.77f, 0.858f)
                cubic(0.89f, 0.812f, 0.942f, 0.75f, 0.952f, 0.69f)
                cubic(0.958f, 0.63f, 0.93f, 0.59f, 0.88f, 0.56f)
                cubic(0.79f, 0.586f, 0.21f, 0.586f, 0.12f, 0.56f)
            },
            loop {
                move(0.34f, 0.858f)
                line(0.66f, 0.858f)
                line(0.7f, 0.906f)
                line(0.3f, 0.906f)
            },
            loop {
                move(0.3f, 0.906f)
                line(0.7f, 0.906f)
                line(0.735f, 0.93f)
                line(0.265f, 0.93f)
            },
        ),
        details = listOf(
            detail {
                move(0.36f, 0.906f)
                line(0.5f, 0.874f)
                line(0.64f, 0.906f)
            },
            detail {
                move(0.412f, 0.906f)
                line(0.5f, 0.888f)
                line(0.588f, 0.906f)
            },
        ),
    )

    fun shape(pieceType: PieceType): PieceShape? = when (pieceType) {
        PieceType.PAWN -> PAWN
        PieceType.KNIGHT -> KNIGHT
        PieceType.BISHOP -> BISHOP
        PieceType.ROOK -> ROOK
        PieceType.QUEEN -> QUEEN
        PieceType.KING -> KING
        PieceType.MAN, PieceType.DAMKA -> null
    }
}

