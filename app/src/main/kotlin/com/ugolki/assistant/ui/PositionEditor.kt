package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.EMPTY
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.TOTAL_SQUARES
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.engine.turned
import com.ugolki.assistant.game.Seat

@Composable
fun PositionEditor(
    onBoardConfigured: (Board, GameRules) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = { onBack() })

    var cells by remember { mutableStateOf(List(TOTAL_SQUARES) { EMPTY }) }
    var placingColor by remember { mutableStateOf(WHITE_MAN) } // что ставим сейчас
    var rules by remember { mutableStateOf<GameRules>(RulesPresets.threeByFour()) }
    var mirrorMode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Пользовательские координаты: строка 0 = ближняя к пользователю (нижняя)
    // userSq = row * 8 + col, row 0..3 = нижняя половина (своя)
    val userHomeRows = 0..3
    val opponentHomeRows = 4..7

    // Целевые клетки для шашек пользователя (белые): дом противника в пользовательских координатах
    val userTargetEngine = rules.target(WHITE).toSet()
    val userTargetUser = userTargetEngine.map { Seat.WHITE.toUser(it) }.toSet()

    // Клетки где уже стоят свои шашки (белые) — нужно подсветить их цели
    val ownPieces = cells.mapIndexed { sq, piece ->
        sq to piece
    }.filter { it.second == WHITE_MAN }
        .map { it.first }
        .toSet()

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
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Выбор цвета шашки которую ставим
        Text(
            text = "Ставить шашку:",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = placingColor == WHITE_MAN,
                onClick = { placingColor = WHITE_MAN },
            )
            Text(
                text = "Белая (моя, нижняя)",
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(24.dp))
            RadioButton(
                selected = placingColor == BLACK_MAN,
                onClick = { placingColor = BLACK_MAN },
            )
            Text(
                text = "Чёрная (соперника, верхняя)",
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Зеркальная расстановка
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = mirrorMode,
                onCheckedChange = { mirrorMode = it },
            )
            Text(
                text = "Зеркальная расстановка",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (mirrorMode) "вкл." else "выкл.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Подсказка
        Text(
            text = if (mirrorMode) {
                "Ставьте шашки на нижней половине доски. " +
                    "Зеркальные клетки на верхней половине подсвечиваются."
            } else {
                "Расставьте шашки обоих сторон. " +
                    "Подсвечены клетки куда должны дойти ваши шашки."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Вычисляем подсветку: только если есть поставленные шашки
        val highlightCells = if (ownPieces.isEmpty()) emptySet<Int>() else
            if (mirrorMode) {
                // Зеркальные клетки для поставленных своих шашек
                ownPieces.flatMap { sq ->
                    val mirrorSq = turned(sq)
                    setOf(mirrorSq)
                }.toSet()
            } else {
                // Целевые клетки (дом противника) если есть свои шашки
                userTargetUser
            }

        // Доска 8x8 (та же отрисовка, что на главном экране)
        BoardView(
            cells = cells,
            seat = Seat.WHITE,
            rules = rules,
            selectedSq = null,
            legalTargets = emptySet(),
            lastMove = null,
            engineMove = null,
            enabled = true,
            onSquareClick = { userSq ->
                val engineSq = Seat.WHITE.toEngine(userSq)
                val newCells = cells.toMutableList()
                val current = newCells[engineSq]

                when {
                    current == EMPTY -> {
                        // Ставим выбранный цвет, но только на своей половине для белых,
                        // на любой клетке для чёрных
                        val isLowerHalf = userSq / 8 in userHomeRows
                        val isUpperHalf = userSq / 8 in opponentHomeRows

                        when (placingColor) {
                            WHITE_MAN -> {
                                // Белые только на нижней половине
                                if (isLowerHalf) newCells[engineSq] = WHITE_MAN
                            }
                            BLACK_MAN -> {
                                // Чёрные только на верхней половине
                                if (isUpperHalf) newCells[engineSq] = BLACK_MAN
                            }
                        }
                    }
                    current == WHITE_MAN || current == BLACK_MAN -> newCells[engineSq] = EMPTY
                }

                // Зеркальная расстановка: при постановке белой на нижней половине
                // ставим чёрную на зеркальную клетку в верхней половине
                if (mirrorMode && current == EMPTY && newCells[engineSq] == WHITE_MAN) {
                    val mirrorEngineSq = turned(engineSq)
                    if (mirrorEngineSq != engineSq && newCells[mirrorEngineSq] == EMPTY) {
                        newCells[mirrorEngineSq] = BLACK_MAN
                    }
                }
                // При удалении белой в зеркальном режиме удаляем и чёрную зеркальную
                if (mirrorMode && current == WHITE_MAN && newCells[engineSq] == EMPTY) {
                    val mirrorEngineSq = turned(engineSq)
                    if (mirrorEngineSq != engineSq && newCells[mirrorEngineSq] == BLACK_MAN) {
                        newCells[mirrorEngineSq] = EMPTY
                    }
                }

                cells = newCells
            },
            targetCells = highlightCells,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = {
                    cells = List(TOTAL_SQUARES) { EMPTY }
                    errorMessage = null
                },
            ) {
                Text(
                    text = "Сбросить",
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
                        onBoardConfigured(board, rules)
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
