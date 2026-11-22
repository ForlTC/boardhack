package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.game.Seat

@Composable
fun PositionEditor(
    onBoardConfigured: (Board) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = { onBack() })

    var cells by remember { mutableStateOf(List(64) { EMPTY }) }
    var placingColor by remember { mutableStateOf(WHITE_MAN) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackArrow(onClick = onBack)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Редактор позиции",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Выбор цвета для размещения
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Размещать:",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(16.dp))
            RadioButton(
                selected = placingColor == WHITE_MAN,
                onClick = { placingColor = WHITE_MAN },
            )
            Text(
                text = "Белая",
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(24.dp))
            RadioButton(
                selected = placingColor == BLACK_MAN,
                onClick = { placingColor = BLACK_MAN },
            )
            Text(
                text = "Чёрная",
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Доска 8x8
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF000000)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (row in 7 downTo 0) {
                Row {
                    for (col in 0 until 8) {
                        val sq = row * 8 + col
                        val piece = cells[sq]
                        val isLight = (row + col) % 2 != 0
                        val squareColor = if (isLight) Color(0xFFEED8B0) else Color(0xFFB58863)

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(squareColor)
                                .clickable {
                                    val newCells = cells.toMutableList()
                                    newCells[sq] = if (piece == EMPTY) placingColor else EMPTY
                                    cells = newCells
                                },
                        ) {
                            if (piece != EMPTY) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (piece == WHITE_MAN) Color(0xFFFAF7EE) else Color(0xFF292724)
                                        )
                                        .border(
                                            1.dp,
                                            if (piece == WHITE_MAN) Color(0xFF4A4036) else Color(0xFFD8D0C0),
                                            CircleShape,
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = {
                    cells = List(64) { EMPTY }
                    errorMessage = null
                },
            ) {
                Text(
                    text = "Очистить",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            TextButton(
                onClick = {
                    val whites = cells.count { it == WHITE_MAN }
                    val blacks = cells.count { it == BLACK_MAN }
                    if (whites == 0 || blacks == 0) {
                        errorMessage = "Поставьте хотя бы по одной шашке каждой стороны"
                    } else {
                        errorMessage = null
                        val board = Board.empty().apply {
                            for (i in cells.indices) {
                                set(i, cells[i])
                            }
                        }
                        onBoardConfigured(board)
                    }
                },
            ) {
                Text(
                    text = "Начать игру",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
