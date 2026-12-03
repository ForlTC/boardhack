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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.games.chess.ChessLevels
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.draughts.DraughtsLevels
import com.ugolki.assistant.voice.BlindApplyMode
import com.ugolki.assistant.voice.SpeechPhrases
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    inputMode: InputMode,
    onInputModeChanged: (InputMode) -> Unit,
    speakWithoutHeadset: Boolean,
    onSpeakWithoutHeadsetChanged: (Boolean) -> Unit,
    ttsSpeechRate: Float,
    onTtsSpeechRateChanged: (Float) -> Unit,
    ttsVolume: Float,
    onTtsVolumeChanged: (Float) -> Unit,
    blindTimeoutSeconds: Int,
    onBlindTimeoutSecondsChanged: (Int) -> Unit,
    blindApplyMode: BlindApplyMode,
    onBlindApplyModeChanged: (BlindApplyMode) -> Unit,
    voiceCancelCommand: String,
    onVoiceCancelCommandChanged: (String) -> Unit,
    voiceRepeatCommand: String,
    onVoiceRepeatCommandChanged: (String) -> Unit,
    phrases: SpeechPhrases,
    onPhrasesChanged: (SpeechPhrases) -> Unit,
    timeBudgetSeconds: Float,
    onTimeBudgetChanged: (Float) -> Unit,
    currentGame: GameId,
    level: Int,
    onLevelChanged: (Int) -> Unit,
    onResetSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val levelNames = when (currentGame) {
        GameId.CHESS -> ChessLevels.LEVEL_NAMES
        GameId.DRAUGHTS -> DraughtsLevels.LEVEL_NAMES
        GameId.CORNERS -> emptyList()
    }
    BackHandler(onBack = { onBack() })

    var showResetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ScreenHeader(title = "Настройки", onBack = onBack)

        Spacer(modifier = Modifier.height(24.dp))

        // ── Режим ввода ──────────────────────────────────────────
        SectionTitle("Режим ввода")
        SettingRadioRow(
            label = "Голосовой ввод",
            selected = inputMode == InputMode.VOICE,
            onClick = { onInputModeChanged(InputMode.VOICE) },
        )
        SettingRadioRow(
            label = "Невидимый ввод (по экрану)",
            selected = inputMode == InputMode.BLIND,
            onClick = { onInputModeChanged(InputMode.BLIND) },
        )

        SectionDivider()

        // ── Озвучка ──────────────────────────────────────────────
        SectionTitle("Озвучка")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = speakWithoutHeadset,
                    role = Role.Checkbox,
                    onClick = { onSpeakWithoutHeadsetChanged(!speakWithoutHeadset) },
                )
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = speakWithoutHeadset, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Озвучивать ходы движка без наушников",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Скорость речи: ${formatRate(ttsSpeechRate)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = ttsSpeechRate,
            onValueChange = onTtsSpeechRateChanged,
            valueRange = 0.5f..2.0f,
            steps = 14,
        )
        Text(
            text = "Громкость: ${(ttsVolume * 100).toInt()} %",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = ttsVolume,
            onValueChange = onTtsVolumeChanged,
            valueRange = 0f..1f,
            steps = 9,
        )

        SectionDivider()

        // ── Невидимый ввод ─────────────────────────────────────────
        SectionTitle("Невидимый ввод")
        Text(
            text = "Кнопку подтверждаете вручную: тап по другой половине или " +
                "кнопка «Подтвердить».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionDivider()

        // ── Голосовые команды ────────────────────────────────────
        SectionTitle("Голосовые команды")
        OutlinedTextField(
            value = voiceCancelCommand,
            onValueChange = onVoiceCancelCommandChanged,
            label = { Text("Команда отмены") },
            placeholder = { Text("нет стоп") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Пусто — команда отключена.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = voiceRepeatCommand,
            onValueChange = onVoiceRepeatCommandChanged,
            label = { Text("Команда повтора") },
            placeholder = { Text("ещё раз") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Пусто — команда отключена.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionDivider()

        // ── Реплики ──────────────────────────────────────────────
        SectionTitle("Реплики")
        Text(
            text = "Что произносит приложение. Пустая реплика не произносится.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        PhraseField("Спрос «откуда»", phrases.askFrom) { onPhrasesChanged(phrases.copy(askFrom = it)) }
        PhraseField("Переход «куда»", phrases.askTo) { onPhrasesChanged(phrases.copy(askTo = it)) }
        PhraseField("Ход применён ({ход} — ход)", phrases.moveApplied) { onPhrasesChanged(phrases.copy(moveApplied = it)) }
        PhraseField("Ход отменён ({ход} — ход)", phrases.moveCancelled) { onPhrasesChanged(phrases.copy(moveCancelled = it)) }
        PhraseField("Спросить применить ({ход} — ход)", phrases.askApply) { onPhrasesChanged(phrases.copy(askApply = it)) }
        PhraseField("Ход невозможен", phrases.moveImpossible) { onPhrasesChanged(phrases.copy(moveImpossible = it)) }
        PhraseField("Ввод прерван", phrases.inputInterrupted) { onPhrasesChanged(phrases.copy(inputInterrupted = it)) }
        PhraseField("Партия закончена", phrases.gameOver) { onPhrasesChanged(phrases.copy(gameOver = it)) }
        PhraseField("Отменять нечего", phrases.nothingToCancel) { onPhrasesChanged(phrases.copy(nothingToCancel = it)) }
        PhraseField("Повтора ещё не было", phrases.noMoveToRepeat) { onPhrasesChanged(phrases.copy(noMoveToRepeat = it)) }

        SectionDivider()

        // ── Команды букв и цифр для голоса ─────────────────────────
        SectionTitle("Команды для голоса")
        Text(
            text = "Своё слово для буквы или цифры. Приложение поймёт его в " +
                "фразе с ходом так же, как команды отмены и повтора.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Слева буквы, справа цифры — каждый столбик пол-экрана.
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Буквы (a–h)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val files = listOf("a", "b", "c", "d", "e", "f", "g", "h")
                files.forEach { f ->
                    val current = phrases.letterCommands[f] ?: ""
                    PhraseField("Буква $f", current) { value ->
                        val without = phrases.letterCommands - f
                        val updated = if (value.isNotBlank()) without + (f to value) else without
                        onPhrasesChanged(phrases.copy(letterCommands = updated))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Цифры (1–8)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val ranks = listOf("1", "2", "3", "4", "5", "6", "7", "8")
                ranks.forEach { r ->
                    val current = phrases.digitCommands[r] ?: ""
                    PhraseField("Цифра $r", current) { value ->
                        val without = phrases.digitCommands - r
                        val updated = if (value.isNotBlank()) without + (r to value) else without
                        onPhrasesChanged(phrases.copy(digitCommands = updated))
                    }
                }
            }
        }

        if (levelNames.isNotEmpty()) {
            SectionDivider()

            // ── Сложность ────────────────────────────────────────
            val safeLevel = level.coerceIn(1, 5)
            SectionTitle("Уровень движка · ${currentGame.displayName}")
            Text(
                text = "$safeLevel. ${levelNames[safeLevel - 1]}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "5",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Slider(
                value = safeLevel.toFloat(),
                onValueChange = { onLevelChanged(it.roundToInt()) },
                valueRange = 1f..5f,
                steps = 3,
            )
            Text(
                text = "Уровень применяется к текущей партии сразу и " +
                    "запоминается отдельно для этой игры.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionDivider()

        // ── Бюджет времени ───────────────────────────────────────
        SectionTitle("Бюджет времени хода · ${currentGame.displayName}")
        Text(
            text = "${timeBudgetSeconds.toInt()} сек",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "1 сек",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "10 сек",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = timeBudgetSeconds,
            onValueChange = onTimeBudgetChanged,
            valueRange = 1f..10f,
            steps = 9,
        )
        Text(
            text = "Сколько движок думает над своим ходом. " +
                "Больше времени — сильнее игра, но дольше ожидание.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(32.dp))

        Button(
            onClick = { showResetDialog = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Сбросить настройки")
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Сбросить настройки?") },
            text = {
                Text("Все настройки вернутся к значениям по умолчанию. " +
                    "Партия и её история останутся без изменений.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetSettings()
                    },
                ) {
                    Text("Сбросить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}

/** Поле реплики: изменение сразу уходит в настройки. */
@Composable
private fun PhraseField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(4.dp))
}


private fun formatRate(rate: Float): String =
    String.format(Locale.US, "%.1f×", rate)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SectionDivider() {
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun SettingRadioRow(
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
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
