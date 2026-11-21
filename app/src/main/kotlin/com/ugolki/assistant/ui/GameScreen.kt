package com.ugolki.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.toUserNotation

@Composable
fun GameScreen(
    state: GameUiState,
    onSquareTap: (Int) -> Unit,
    onInputChange: (String) -> Unit,
    onSubmitInput: () -> Unit,
    onUndo: () -> Unit,
    onNewGame: (Seat) -> Unit,
) {
    var showNewGame by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Header(state)
        Spacer(Modifier.height(8.dp))
        StatusCard(state)
        Spacer(Modifier.height(12.dp))

        BoardView(
            cells = state.cells,
            seat = state.seat,
            selectedSq = state.selectedSq,
            legalTargets = state.legalTargets,
            lastMove = state.lastMove,
            engineMove = state.engineMove,
            enabled = !state.isGameOver,
            onSquareClick = onSquareTap,
        )

        Spacer(Modifier.height(12.dp))
        InputRow(state, onInputChange, onSubmitInput)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onUndo,
                enabled = state.canUndo,
                modifier = Modifier.weight(1f),
            ) {
                Text("Отменить")
            }
            OutlinedButton(
                onClick = { showNewGame = true },
                modifier = Modifier.weight(1f),
            ) {
                Text("Новая игра")
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showNewGame) {
        NewGameDialog(
            currentSeat = state.seat,
            onDismiss = { showNewGame = false },
            onStart = { seat ->
                showNewGame = false
                onNewGame(seat)
            },
        )
    }
}

@Composable
private fun Header(state: GameUiState) {
    val badge = when {
        state.isGameOver -> "КОНЕЦ"
        state.isThinking -> "ДУМАЮ…"
        state.isUserTurn -> "ХОД ЗА ВАС"
        else -> "ХОД СОПЕРТНИКА"
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Уголки",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (state.seat == Seat.WHITE) {
                    "Вы играете белыми, ходы делает движок"
                } else {
                    "Вы играете чёрными, ходы делает движок"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
        ) {
            Text(
                text = badge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun StatusCard(state: GameUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = statusText(state),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "полуход ${state.plyCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.isThinking) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text("Движок выбирает ход за вас…", style = MaterialTheme.typography.bodySmall)
            }

            val engineMove = state.engineMove
            if (engineMove != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Сыграно за вас: ${engineMove.toUserNotation(state.seat)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (state.engineDepth > 0) {
                    Text(
                        text = "глубина ${state.engineDepth}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.lastMove
                        ?.let { "Последний ход: ${it.toUserNotation(state.seat)}" }
                        ?: "Партия начата",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val message = state.message
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun InputRow(
    state: GameUiState,
    onInputChange: (String) -> Unit,
    onSubmitInput: () -> Unit,
) {
    val label = when {
        state.isGameOver -> "Партия закончена"
        state.isUserTurn -> "Ход за вас — ходит движок"
        else -> "Ход соперника"
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = state.input,
            onValueChange = onInputChange,
            modifier = Modifier.weight(1f),
            label = { Text(label) },
            placeholder = { Text("b2 b4 или 6 1 6 2") },
            singleLine = true,
            enabled = state.canEnterInput,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmitInput() }),
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onSubmitInput,
            enabled = state.canEnterInput,
            modifier = Modifier.height(56.dp),
        ) {
            Text("Ход")
        }
    }
}

@Composable
private fun NewGameDialog(
    currentSeat: Seat,
    onDismiss: () -> Unit,
    onStart: (Seat) -> Unit,
) {
    var selected by remember { mutableStateOf(currentSeat) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая игра") },
        text = {
            Column {
                Text("За кого играет движок?")
                Spacer(Modifier.height(8.dp))
                SeatOption(
                    label = "Белые",
                    selected = selected == Seat.WHITE,
                    onClick = { selected = Seat.WHITE },
                )
                SeatOption(
                    label = "Чёрные",
                    selected = selected == Seat.BLACK,
                    onClick = { selected = Seat.BLACK },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Текущая партия будет сброшена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(selected) }) {
                Text("Начать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun SeatOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

private fun statusText(state: GameUiState): String = when {
    state.status == WHITE_WINS ->
        if (state.seat.engineSide == WHITE) "Вы победили" else "Победил соперник"
    state.status == BLACK_WINS ->
        if (state.seat.engineSide == BLACK) "Вы победили" else "Победил соперник"
    state.status == DRAW -> "Ничья"
    state.isThinking -> "Движок думает"
    state.isUserTurn -> "Ход за вас"
    else -> "Ход соперника"
}
