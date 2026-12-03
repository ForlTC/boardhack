package com.ugolki.assistant.ui

import com.ugolki.assistant.games.core.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * Проверка геометрии фигур: точки в пределах квадрата, замкнутость
 * контуров, симметрия, порядок высот и структура (чтобы фигуры не
 * перепутались местами). Отрисовка на устройстве не нужна — геометрия
 * держится в чистом Kotlin.
 */
class ChessPieceGeometryTest {

    private val chess = listOf(
        PieceType.PAWN, PieceType.KNIGHT, PieceType.BISHOP,
        PieceType.ROOK, PieceType.QUEEN, PieceType.KING,
    )
    private val symmetric = chess - PieceType.KNIGHT

    @Test
    fun testNonChessPiecesHaveNoShape() {
        assertNull(ChessPieceGeometry.shape(PieceType.MAN))
        assertNull(ChessPieceGeometry.shape(PieceType.DAMKA))
    }

    @Test
    fun testEveryChessPieceHasClosedContours() {
        chess.forEach { type ->
            val shape = ChessPieceGeometry.shape(type)
            assertTrue("нет геометрии у $type", shape != null)
            val contours = shape!!.loops
            assertTrue("нет контуров у $type", contours.isNotEmpty())
            contours.forEachIndexed { index, ops ->
                val last = ops.last()
                assertTrue(
                    "контур $index у $type не замкнут (последний op $last)",
                    last is PieceOp.Close || last is PieceOp.Ball,
                )
            }
            (shape.loops + shape.details).flatten().forEach { op ->
                opPoints(op).forEach { (x, y) ->
                    assertTrue("$type: x=$x вне квадрата", x >= -0.001f && x <= 1.001f)
                    assertTrue("$type: y=$y вне квадрата", y >= -0.001f && y <= 1.001f)
                }
            }
        }
    }

    /** Пешка, ладья, слон, ферзь и король симметричны относительно центра. */
    @Test
    fun testSymmetricPiecesMirrorToThemselves() {
        symmetric.forEach { type ->
            val shape = ChessPieceGeometry.shape(type)!!
            val all = shape.loops + shape.details
            fun contour(parts: List<List<PieceOp>>) = parts.flatten()
                .flatMap { opPoints(it) }
                .map { it.round() }
                .distinct()
                .sortedWith(byFirstThenSecond())
            // Симметрия проверяется по всей фигуре: парные элементы (шипы
            // ферзя, лепестки короля) по очереди несимметричны, но зеркало
            // одного всегда есть в фигуре.
            assertEquals(
                "$type: фигура несимметрична",
                contour(all), contour(all.map { ops -> ops.map { it.mirrored() } }),
            )
        }
    }

    /** Конь единственный несимметричный — он смотрит влево. */
    @Test
    fun testKnightFacesLeft() {
        val knight = ChessPieceGeometry.shape(PieceType.KNIGHT)!!
        val head = knight.loops.first()
        val xs = head.flatMap { opPoints(it) }.map { it.first }
        assertTrue("конь должен быть шире слева", xs.min() < 0.25f)
    }

    /** Основание у всех фигур на одной линии, высоты различаются правильно. */
    @Test
    fun testHeightOrderAndBaseLine() {
        val tops = chess.associateWith { topOf(it) }
        val bottoms = chess.associateWith { bottomOf(it) }
        chess.forEach { type ->
            assertEquals("у $type основание не на линии 0.93", 0.93f, bottoms.getValue(type), 0.005f)
        }
        assertTrue("король высокий", tops.getValue(PieceType.KING) < 0.20f)
        assertTrue("ферзь высокий", tops.getValue(PieceType.QUEEN) < 0.22f)
        assertTrue(
            "пешка — самая низкая",
            tops.getValue(PieceType.PAWN) > tops.getValue(PieceType.KING),
        )
        assertTrue(
            "пешка ниже ладьи",
            tops.getValue(PieceType.PAWN) > tops.getValue(PieceType.ROOK),
        )
    }

    /** Ферзь: три шара и три шипа; король: три шара; слон: крест. */
    @Test
    fun testPiecesAreNotConfused() {
        val queen = ChessPieceGeometry.shape(PieceType.QUEEN)!!
        assertEquals("у ферзя три шара", 3, queen.loops.count { it.singleOrNull() is PieceOp.Ball })
        assertEquals("у ферзя два шипа в контурах", 3, queen.loops.count { ops ->
            ops.firstOrNull() is PieceOp.Move && ops.count { it is PieceOp.Line } == 2
        })
        assertEquals("у ферзя две дужки основания", 2, queen.details.size)

        val king = ChessPieceGeometry.shape(PieceType.KING)!!
        assertEquals(
            "у короля три шара (коронa и два лепестка)",
            3, king.loops.count { it.singleOrNull() is PieceOp.Ball },
        )

        val bishop = ChessPieceGeometry.shape(PieceType.BISHOP)!!
        assertEquals("у слона крест из двух линий", 2, bishop.details.size)

        val knight = ChessPieceGeometry.shape(PieceType.KNIGHT)!!
        assertTrue("у коня должна быть грива", knight.details.size >= 5)

        val rook = ChessPieceGeometry.shape(PieceType.ROOK)!!
        val roof = rook.loops.first()
        assertEquals("у ладьи кровля из 13 отрезков (3 зубца)", 13, roof.count { it is PieceOp.Line })
    }

    // ── Помощники ──────────────────────────────────────────────────

    /** Точки одного опса: контрольные и конечные. */
    private fun opPoints(op: PieceOp): List<Pair<Float, Float>> = when (op) {
        is PieceOp.Move -> listOf(op.x to op.y)
        is PieceOp.Line -> listOf(op.x to op.y)
        is PieceOp.Cubic -> listOf(op.c1x to op.c1y, op.c2x to op.c2y, op.x to op.y)
        is PieceOp.Ball -> listOf(
            (op.cx - op.r) to op.cy, (op.cx + op.r) to op.cy,
            op.cx to (op.cy - op.r), op.cx to (op.cy + op.r),
        )
        is PieceOp.Close -> emptyList()
    }

    private fun byFirstThenSecond(): Comparator<Pair<Float, Float>> =
        Comparator { a, b ->
            val first = a.first.compareTo(b.first)
            if (first != 0) first else a.second.compareTo(b.second)
        }

    /** Округление до тысячных: сравнение идёт по геометрии, не по float. */
    private fun Pair<Float, Float>.round(): Pair<Float, Float> =
        (Math.round(first * 1000f) / 1000f) to (Math.round(second * 1000f) / 1000f)

    private fun topOf(type: PieceType): Float {
        var minY = 1f
        ChessPieceGeometry.shape(type)!!.let { shape ->
            (shape.loops + shape.details).forEach { ops ->
                ops.flatMap { opPoints(it) }.forEach { (_, y) -> minY = min(minY, y) }
            }
        }
        return minY
    }

    private fun bottomOf(type: PieceType): Float {
        var maxY = 0f
        ChessPieceGeometry.shape(type)!!.loops.forEach { ops ->
            ops.flatMap { opPoints(it) }.forEach { (_, y) -> maxY = max(maxY, y) }
        }
        return maxY
    }
}