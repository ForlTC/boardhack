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
import com.ugolki.assistant.engine.BLACK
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
    var rules by remember { mutableStateOf<GameRules>(GameRules.STANDARD) }
    var mirrorMode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Пользователь всегда играет белыми: ближний угол (дом белых) — его шашки,
    // за них будет играть движок. Цель — дом чёрных (противоположный угол).
    val userHome = rules.home(WHITE)
    val userTarget = rules.target(WHITE) // дом чёрных — куда нужно привести шашки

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

        // Пресет расстановки
        Text(
            text = "Расстановка:",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        RulesPresets.all().forEach { (name, rule) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = rules.id == rule.id,
                    onClick = {
                        rules = rule
                        cells = List(TOTAL_SQUARES) { EMPTY }
                    },
                )
                Text(
                    text = name,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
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
            text = "Ближний угол — ваши шашки (за них играет движок). " +
                "Подсвеченная зона — цель, куда нужно привести шашки.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(12.dp))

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
                        // Ставим белую шашку (моя, ближний угол) или чёрную (дальний угол)
                        val isUserHome = userHome.contains(engineSq)
                        newCells[engineSq] = if (isUserHome || !mirrorMode) WHITE_MAN else BLACK_MAN
                    }
                    current == WHITE_MAN -> newCells[engineSq] = EMPTY
                    current == BLACK_MAN -> newCells[engineSq] = EMPTY
                }

                // Зеркальная расстановка: при постановке на ближний угол ставим чёрную на противоположную
                if (mirrorMode && current == EMPTY && newCells[engineSq] == WHITE_MAN) {
                    val mirrorEngineSq = turned(engineSq)
                    if (mirrorEngineSq != engineSq && newCells[mirrorEngineSq] == EMPTY) {
                        newCells[mirrorEngineSq] = BLACK_MAN
                    }
                }

                cells = newCells
            },
            targetCells = userTarget.toSet(),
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
