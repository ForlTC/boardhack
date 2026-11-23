package com.ugolki.assistant.ui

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.engine.opponentOf
import com.ugolki.assistant.game.Seat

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
private val UserHomeTint = Color(0x262E7D32)
private val OpponentHomeTint = Color(0x26C62828)
private val TargetZoneTint = Color(0x4A2E7D32)

/**
 * Доска всегда рисуется из системы координат пользователя: строка 1 внизу,
 * столбец 1 слева. При игре за чёрных клетки переводятся в канонические
 * координаты через [Seat].
 */
@Composable
fun BoardView(
    cells: List<Int>,
    seat: Seat,
    rules: GameRules,
    selectedSq: Int?,
    legalTargets: Set<Int>,
    lastMove: Move?,
    engineMove: Move?,
    enabled: Boolean,
    onSquareClick: (Int) -> Unit,
    targetCells: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
) {
    val labelColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val labelSize = 18.dp
        val cell = (maxWidth - labelSize) / 8f

        Row(
            modifier = Modifier.width(maxWidth),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.width(labelSize)) {
                for (visualRow in 0..7) {
                    Box(
                        modifier = Modifier
                            .width(labelSize)
                            .height(cell),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${8 - visualRow}",
                            fontSize = 11.sp,
                            color = labelColor,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Column {
                for (visualRow in 0..7) {
                    Row {
                        for (visualCol in 0..7) {
                            val userSq = (7 - visualRow) * 8 + visualCol
                            val engineSq = seat.toEngine(userSq)
                            val piece = cells.getOrElse(engineSq) { EMPTY }
                            val isLast = lastMove != null &&
                                (lastMove.from == engineSq || lastMove.to == engineSq)
                            val isEngineMove = engineMove != null &&
                                (engineMove.from == engineSq || engineMove.to == engineSq)
                            SquareCell(
                                engineSq = engineSq,
                                userSq = userSq,
                                piece = piece,
                                seat = seat,
                                rules = rules,
                                selected = selectedSq == engineSq,
                                target = engineSq in legalTargets,
                                targetCell = engineSq in targetCells,
                                isLast = isLast,
                                isSuggestion = isEngineMove,
                                enabled = enabled,
                                cell = cell,
                                onClick = { onSquareClick(userSq) },
                            )
                        }
                    }
                }

                Row {
                    for (visualCol in 0..7) {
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

@Composable
private fun SquareCell(
    engineSq: Int,
    userSq: Int,
    piece: Int,
    seat: Seat,
    rules: GameRules,
    selected: Boolean,
    target: Boolean,
    targetCell: Boolean,
    isLast: Boolean,
    isSuggestion: Boolean,
    enabled: Boolean,
    cell: Dp,
    onClick: () -> Unit,
) {
    val row = userSq / 8
    val col = userSq % 8
    val base = if ((row + col) % 2 == 0) DarkSquare else LightSquare
    // Дома берутся из правил (канонические координаты), переводим в пользовательские.
    val userHome = rules.home(seat.engineSide).contains(seat.toUser(engineSq))
    val opponentHome = rules.home(opponentOf(seat.engineSide)).contains(seat.toUser(engineSq))
    // Целевая зона — дом противника, куда нужно привести шашки.
    val isTargetZone = targetCell

    val pieceDescription = when (piece) {
        WHITE_MAN -> if (seat.engineSide == WHITE) "ваша шашка" else "шашка соперника"
        BLACK_MAN -> if (seat.engineSide == BLACK) "ваша шашка" else "шашка соперника"
        else -> "пусто"
    }
    val description = "${seat.userSquareName(engineSq)}, $pieceDescription"

    Box(
        modifier = Modifier
            .size(cell)
            .background(base)
            .then(if (userHome) Modifier.background(UserHomeTint) else Modifier)
            .then(if (opponentHome) Modifier.background(OpponentHomeTint) else Modifier)
            .then(if (isTargetZone && !opponentHome) Modifier.background(TargetZoneTint) else Modifier)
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

        if (piece != EMPTY) {
            val pieceColor = if (piece == WHITE_MAN) WhitePieceColor else BlackPieceColor
            val borderColor = if (piece == WHITE_MAN) WhitePieceBorder else BlackPieceBorder
            Box(
                modifier = Modifier
                    .fillMaxSize(0.72f)
                    .clip(CircleShape)
                    .background(pieceColor)
                    .border(1.dp, borderColor, CircleShape),
            )
        }
    }
}
