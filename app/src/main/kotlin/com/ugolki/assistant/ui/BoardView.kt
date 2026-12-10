package com.ugolki.assistant.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.core.UiMove

private val LightSquare = Color(0xFFEED8B0)
private val DarkSquare = Color(0xFFB58863)
private val WhitePieceColor = Color(0xFFFAF7EE)
private val BlackPieceColor = Color(0xFF292724)
private val WhitePieceBorder = Color(0xFF4A4036)
private val BlackPieceBorder = Color(0xFFD8D0C0)
private val SelectedBorder = Color(0xFF1E88E5)
private val SuggestionBorder = Color(0xFFFFB300)
private val LastMoveBorder = Color(0x773C2A1A)
private val TargetDot = Color(0xAA2E7D32)
private val WhiteTargetTint = Color(0x59FAF7EE)
private val BlackTargetTint = Color(0x59292724)

/**
 * Доска всегда рисуется из системы координат пользователя: строка 1 внизу,
 * столбец 1 слева. При игре за чёрных клетки переводятся в канонические
 * координаты через [Seat]. [boardSize] — клетки в ряде (8 у уголков и
 * шашек, 10 у международных шашек позже).
 */
@Composable
fun BoardView(
    cells: List<PieceView?>,
    seat: Seat,
    boardSize: Int = 8,
    ownSide: Int,
    selectedSq: Int?,
    legalTargets: Set<Int>,
    lastMove: UiMove?,
    engineMove: UiMove?,
    enabled: Boolean,
    onSquareClick: (Int) -> Unit,
    whiteTargetCells: Set<Int> = emptySet(),
    blackTargetCells: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val labelColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
    val lastLabel = boardSize - 1

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().testTag("game_board"),
        contentAlignment = Alignment.Center,
    ) {
        val labelSize = 18.dp
        val cell = (maxWidth - labelSize) / boardSize

        if (seat.labelsFlipped) {
            // Перевёрнутая рамка: буквы сверху (h→a слева направо),
            // цифры справа (1 сверху, 8 снизу).
            Column(modifier = Modifier.width(maxWidth)) {
                Row {
                    for (visualCol in 0..lastLabel) {
                        Box(
                            modifier = Modifier
                                .width(cell)
                                .height(labelSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = seat.fileLabel(visualCol).toString(),
                                fontSize = 11.sp,
                                color = labelColor,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                for (visualRow in 0..lastLabel) {
                    Row {
                        for (visualCol in 0..lastLabel) {
                            SquareAt(
                                seat = seat,
                                boardSize = boardSize,
                                visualRow = visualRow,
                                visualCol = visualCol,
                                cells = cells,
                                ownSide = ownSide,
                                selectedSq = selectedSq,
                                legalTargets = legalTargets,
                                lastMove = lastMove,
                                engineMove = engineMove,
                                whiteTargetCells = whiteTargetCells,
                                blackTargetCells = blackTargetCells,
                                enabled = enabled,
                                cell = cell,
                                onSquareClick = onSquareClick,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(labelSize)
                                .height(cell),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = seat.rankLabel(visualRow).toString(),
                                fontSize = 11.sp,
                                color = labelColor,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.width(maxWidth),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.width(labelSize)) {
                    for (visualRow in 0..lastLabel) {
                        Box(
                            modifier = Modifier
                                .width(labelSize)
                                .height(cell),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${boardSize - visualRow}",
                                fontSize = 11.sp,
                                color = labelColor,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Column {
                    for (visualRow in 0..lastLabel) {
                        Row {
                            for (visualCol in 0..lastLabel) {
                                SquareAt(
                                    seat = seat,
                                    boardSize = boardSize,
                                    visualRow = visualRow,
                                    visualCol = visualCol,
                                    cells = cells,
                                    ownSide = ownSide,
                                    selectedSq = selectedSq,
                                    legalTargets = legalTargets,
                                    lastMove = lastMove,
                                    engineMove = engineMove,
                                    whiteTargetCells = whiteTargetCells,
                                    blackTargetCells = blackTargetCells,
                                    enabled = enabled,
                                    cell = cell,
                                    onSquareClick = onSquareClick,
                                )
                            }
                        }
                    }

                    Row {
                        for (visualCol in 0..lastLabel) {
                            Box(
                                modifier = Modifier
                                    .width(cell)
                                    .height(labelSize),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = ('a' + visualCol).toString(),
                                    fontSize = 11.sp,
                                    color = labelColor,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Клетка доски по визуальной позиции — общая для обеих раскладок подписей. */
@Composable
private fun SquareAt(
    seat: Seat,
    boardSize: Int,
    visualRow: Int,
    visualCol: Int,
    cells: List<PieceView?>,
    ownSide: Int,
    selectedSq: Int?,
    legalTargets: Set<Int>,
    lastMove: UiMove?,
    engineMove: UiMove?,
    whiteTargetCells: Set<Int>,
    blackTargetCells: Set<Int>,
    enabled: Boolean,
    cell: Dp,
    onSquareClick: (Int) -> Unit,
) {
    val userSq = seat.userSqAt(visualRow, visualCol)
    val engineSq = seat.toEngine(userSq)
    val piece = cells.getOrElse(engineSq) { null }
    val isLast = lastMove != null &&
        (lastMove.from == engineSq || lastMove.to == engineSq)
    val isEngineMove = engineMove != null &&
        (engineMove.from == engineSq || engineMove.to == engineSq)
    SquareCell(
        engineSq = engineSq,
        userSq = userSq,
        boardSize = boardSize,
        piece = piece,
        seat = seat,
        ownSide = ownSide,
        selected = selectedSq == engineSq,
        target = engineSq in legalTargets,
        whiteTarget = engineSq in whiteTargetCells,
        blackTarget = engineSq in blackTargetCells,
        isLast = isLast,
        isSuggestion = isEngineMove,
        enabled = enabled,
        cell = cell,
        onClick = { onSquareClick(userSq) },
    )
}

@Composable
private fun SquareCell(
    engineSq: Int,
    userSq: Int,
    boardSize: Int,
    piece: PieceView?,
    seat: Seat,
    ownSide: Int,
    selected: Boolean,
    target: Boolean,
    whiteTarget: Boolean,
    blackTarget: Boolean,
    isLast: Boolean,
    isSuggestion: Boolean,
    enabled: Boolean,
    cell: Dp,
    onClick: () -> Unit,
) {
    val row = userSq / boardSize
    val col = userSq % boardSize
    val base = if ((row + col) % 2 == 0) DarkSquare else LightSquare

    val s = LocalStrings.current
    val pieceDescription = when (piece) {
        null -> s.t("пусто", "empty")
        else -> if (piece.side == ownSide) {
            s.t("ваша шашка", "your piece")
        } else {
            s.t("шашка соперника", "opponent's piece")
        }
    }
    val description = "${seat.userSquareName(engineSq)}, $pieceDescription"

    Box(
        modifier = Modifier
            .size(cell)
            .background(base)
            .then(
                if (whiteTarget) {
                    Modifier.background(WhiteTargetTint)
                } else {
                    Modifier
                },
            )
            .then(
                if (blackTarget) {
                    Modifier.background(BlackTargetTint)
                } else {
                    Modifier
                },
            )
            .then(
                if (isLast) {
                    Modifier.border(2.dp, LastMoveBorder, RoundedCornerShape(2.dp))
                } else {
                    Modifier
                },
            )
            .then(
                if (isSuggestion) {
                    Modifier.border(3.dp, SuggestionBorder, RoundedCornerShape(2.dp))
                } else {
                    Modifier
                },
            )
            .then(
                if (selected) {
                    Modifier.border(3.dp, SelectedBorder, RoundedCornerShape(2.dp))
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (target) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.28f)
                    .clip(CircleShape)
                    .background(TargetDot),
            )
        }

        if (piece != null) {
            PieceIcon(piece)
        }
    }
}

/**
 * Отрисовка фигуры: уголки/шашки — кружок цвета стороны (дамка —
 * с короной); шахматы — SVG-набор Cburnett ([ChessPieceIcon]).
 */
@Composable
private fun PieceIcon(piece: PieceView) {
    when (piece.type) {
        PieceType.PAWN,
        PieceType.KNIGHT,
        PieceType.BISHOP,
        PieceType.ROOK,
        PieceType.QUEEN,
        PieceType.KING,
        -> ChessPieceIcon(
            pieceType = piece.type,
            side = piece.side,
            modifier = Modifier.fillMaxSize(0.92f),
        )
        else -> {
            val pieceColor = if (piece.side == com.ugolki.assistant.engine.WHITE) {
                WhitePieceColor
            } else {
                BlackPieceColor
            }
            val borderColor = if (piece.side == com.ugolki.assistant.engine.WHITE) {
                WhitePieceBorder
            } else {
                BlackPieceBorder
            }
            Box(
                modifier = Modifier
                    .fillMaxSize(0.72f)
                    .clip(CircleShape)
                    .background(pieceColor)
                    .border(1.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (piece.type == PieceType.DAMKA) {
                    DamkaCrown(borderColor)
                }
            }
        }
    }
}

/** Корона дамки: три острых зубца поперёк верхней половины круга. */
@Composable
private fun DamkaCrown(color: Color) {
    Canvas(modifier = Modifier.fillMaxSize(0.62f)) {
        val w = size.width
        val baseY = size.height * 0.62f
        val peakY = size.height * 0.18f
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawPath(
            path = Path().apply {
                moveTo(w * 0.08f, baseY)
                lineTo(w * 0.24f, peakY)
                lineTo(w * 0.5f, baseY * 0.72f)
                lineTo(w * 0.76f, peakY)
                lineTo(w * 0.92f, baseY)
                close()
            },
            color = color,
            style = stroke,
        )
    }
}
