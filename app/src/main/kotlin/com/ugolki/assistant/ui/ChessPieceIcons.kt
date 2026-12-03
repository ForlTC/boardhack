package com.ugolki.assistant.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.games.core.PieceType

// Цвета сняты с образца: светло-серая фигура с тёмным контуром и такая же
// по форме тёмно-серая фигура. Доска остаётся своей — меняются только фигуры.
private val ChessWhiteFillTop = Color(0xFFB5C3C6)
private val ChessWhiteFillBottom = Color(0xFF9BA1AD)
private val ChessBlackFillTop = Color(0xFF666B71)
private val ChessBlackFillBottom = Color(0xFF3C434B)
private val ChessWhiteBorder = Color(0xFF393F4B)
private val ChessBlackBorder = Color(0xFF10141A)

/**
 * Толщина обводки — доля от стороны квадрата фигуры. Обводка тончайшая и
 * без круглых колпачков, поэтому силуэт не «пухнет», а вершины остаются
 * острыми. Меняя эту константу, можно сделать контур жирнее или тоньше.
 */
private const val PIECE_STROKE = 0.028f

/** Шахматная фигура — векторная отрисовка по образцу классического набора. */
@Composable
fun ChessPieceIcon(
    pieceType: PieceType,
    side: Int,
    modifier: Modifier = Modifier,
) {
    val shape = ChessPieceGeometry.shape(pieceType) ?: return
    val white = side == WHITE
    val fillTop = if (white) ChessWhiteFillTop else ChessBlackFillTop
    val fillBottom = if (white) ChessWhiteFillBottom else ChessBlackFillBottom
    val border = if (white) ChessWhiteBorder else ChessBlackBorder

    Canvas(modifier.fillMaxSize()) {
        // Фигура масштабируется под меньшую сторону холста и центрируется,
        // поэтому в палитре редактора и на клетке доски она совпадает.
        val s = size.minDimension
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f
        val lineWidth = s * PIECE_STROKE
        val outline = Stroke(width = lineWidth, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
        val inner = Stroke(width = lineWidth * 0.92f, cap = StrokeCap.Round)

        shape.loops.forEach { ops ->
            val path = piecePath(ops, s, ox, oy)
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(fillTop, fillBottom),
                    startY = oy,
                    endY = oy + s,
                ),
            )
            drawPath(path = path, color = border, style = outline)
        }
        // Внутренние детали — только обводка, цветом контура.
        shape.details.forEach { ops ->
            drawPath(
                path = piecePath(ops, s, ox, oy),
                color = border,
                style = inner,
            )
        }
    }
}

/** Контур геометрии в пиксели холста: единичный квадрат → (ox, oy, s). */
private fun DrawScope.piecePath(ops: List<PieceOp>, s: Float, ox: Float, oy: Float): Path =
    Path().apply {
        for (op in ops) {
            when (op) {
                is PieceOp.Move -> moveTo(ox + op.x * s, oy + op.y * s)
                is PieceOp.Line -> lineTo(ox + op.x * s, oy + op.y * s)
                is PieceOp.Cubic -> cubicTo(
                    ox + op.c1x * s, oy + op.c1y * s,
                    ox + op.c2x * s, oy + op.c2y * s,
                    ox + op.x * s, oy + op.y * s,
                )
                is PieceOp.Ball -> {
                    val left = ox + (op.cx - op.r) * s
                    val top = oy + (op.cy - op.r) * s
                    val right = ox + (op.cx + op.r) * s
                    val bottom = oy + (op.cy + op.r) * s
                    moveTo(left, oy + op.cy * s)
                    addOval(Rect(left, top, right, bottom))
                }
                is PieceOp.Close -> close()
            }
        }
    }