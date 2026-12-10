package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ugolki.assistant.games.chess.ChessLevels
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.draughts.DraughtsLevels
import com.ugolki.assistant.i18n.AppLanguage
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
    language: AppLanguage,
    onLanguageChanged: (AppLanguage) -> Unit,
    updateChecksEnabled: Boolean = true,
    onUpdateChecksEnabledChanged: (Boolean) -> Unit = {},
    onOpenHelp: () -> Unit,
    onResetSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val s = LocalStrings.current
    val levelNames = when (currentGame) {
        GameId.CHESS -> ChessLevels.levelNames(language)
        GameId.DRAUGHTS -> DraughtsLevels.levelNames(language)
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
        ScreenHeader(title = s.t("Настройки", "Settings"), onBack = onBack)

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = onOpenHelp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(s.t("Как пользоваться", "How to use"))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ── Язык ────────────────────────────────────────────────
        SectionTitle(s.t("Язык", "Language"))
        SettingRadioRow(
            label = "Русский",
            selected = language == AppLanguage.RU,
            onClick = { onLanguageChanged(AppLanguage.RU) },
        )
        SettingRadioRow(
            label = "English",
            selected = language == AppLanguage.EN,
            onClick = { onLanguageChanged(AppLanguage.EN) },
        )

        SectionDivider()

        // ── Режим ввода ──────────────────────────────────────────
        SectionTitle(s.t("Режим ввода", "Input mode"))
        SettingRadioRow(
            label = s.t("Голосовой ввод", "Voice input"),
            selected = inputMode == InputMode.VOICE,
            onClick = { onInputModeChanged(InputMode.VOICE) },
        )
        SettingRadioRow(
            label = s.t("Невидимый ввод (по экрану)", "Invisible input (screen taps)"),
            selected = inputMode == InputMode.BLIND,
            onClick = { onInputModeChanged(InputMode.BLIND) },
        )

        SectionDivider()

        // ── Озвучка ──────────────────────────────────────────────
        SectionTitle(s.t("Озвучка", "Speech"))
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
                text = s.t(
                    "Озвучивать ходы движка без наушников",
                    "Speak engine moves without headphones",
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.t("Скорость речи", "Speech rate") + ": ${formatRate(ttsSpeechRate)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = ttsSpeechRate,
            onValueChange = onTtsSpeechRateChanged,
            valueRange = 0.5f..2.0f,
            steps = 14,
        )
        Text(
            text = s.t("Громкость", "Volume") + ": ${(ttsVolume * 100).toInt()} %",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = ttsVolume,
            onValueChange = onTtsVolumeChanged,
            valueRange = 0f..1f,
            steps = 9,
        )

        SectionDivider()

        // ── Голосовые команды ────────────────────────────────────
        SectionTitle(s.t("Голосовые команды", "Voice commands"))
        OutlinedTextField(
            value = voiceCancelCommand,
            onValueChange = onVoiceCancelCommandChanged,
            label = { Text(s.t("Команда отмены", "Cancel command")) },
            placeholder = { Text(s.t("нет стоп", "cancel")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = s.t("Пусто — команда отключена.", "Empty — command disabled."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = voiceRepeatCommand,
            onValueChange = onVoiceRepeatCommandChanged,
            label = { Text(s.t("Команда повтора", "Repeat command")) },
            placeholder = { Text(s.t("ещё раз", "repeat")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = s.t("Пусто — команда отключена.", "Empty — command disabled."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // ── Буквы и цифры для голоса ───────────────────────────────
        Spacer(Modifier.height(12.dp))
        Text(
            text = s.t(
                "Своё слово для буквы или цифры. Приложение поймёт его в " +
                    "фразе с ходом так же, как команды отмены и повтора.",
                "Your own word for a letter or digit. The app understands it " +
                    "in a move phrase just like the cancel and repeat commands.",
            ),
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
                    text = s.t("Буквы (a–h)", "Letters (a–h)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val files = listOf("a", "b", "c", "d", "e", "f", "g", "h")
                files.forEach { f ->
                    val current = phrases.letterCommands[f] ?: ""
                    PhraseField(s.t("Буква $f", "Letter $f"), current) { value ->
                        val without = phrases.letterCommands - f
                        val updated = if (value.isNotBlank()) without + (f to value) else without
                        onPhrasesChanged(phrases.copy(letterCommands = updated))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.t("Цифры (1–8)", "Digits (1–8)"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val ranks = listOf("1", "2", "3", "4", "5", "6", "7", "8")
                ranks.forEach { r ->
                    val current = phrases.digitCommands[r] ?: ""
                    PhraseField(s.t("Цифра $r", "Digit $r"), current) { value ->
                        val without = phrases.digitCommands - r
                        val updated = if (value.isNotBlank()) without + (r to value) else without
                        onPhrasesChanged(phrases.copy(digitCommands = updated))
                    }
                }
            }
        }

        SectionDivider()

        // ── Реплики ──────────────────────────────────────────────
        SectionTitle(s.t("Реплики", "Phrases"))
        Text(
            text = s.t(
                "Что произносит приложение. Пустая реплика не произносится.",
                "What the app says. An empty phrase is not spoken.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        PhraseField(s.t("Спрос «откуда»", "Prompt \"from\""), phrases.askFrom) { onPhrasesChanged(phrases.copy(askFrom = it)) }
        PhraseField(s.t("Переход «куда»", "Prompt \"to\""), phrases.askTo) { onPhrasesChanged(phrases.copy(askTo = it)) }
        PhraseField(s.t("Ход применён ({ход} — ход)", "Move applied ({move} — move)"), phrases.moveApplied) { onPhrasesChanged(phrases.copy(moveApplied = it)) }
        PhraseField(s.t("Ход отменён ({ход} — ход)", "Move cancelled ({move} — move)"), phrases.moveCancelled) { onPhrasesChanged(phrases.copy(moveCancelled = it)) }
        PhraseField(s.t("Спросить применить ({ход} — ход)", "Ask to apply ({move} — move)"), phrases.askApply) { onPhrasesChanged(phrases.copy(askApply = it)) }
        PhraseField(s.t("Ход невозможен", "Move impossible"), phrases.moveImpossible) { onPhrasesChanged(phrases.copy(moveImpossible = it)) }
        PhraseField(s.t("Ввод прерван", "Input interrupted"), phrases.inputInterrupted) { onPhrasesChanged(phrases.copy(inputInterrupted = it)) }
        PhraseField(s.t("Партия закончена", "Game over"), phrases.gameOver) { onPhrasesChanged(phrases.copy(gameOver = it)) }
        PhraseField(s.t("Отменять нечего", "Nothing to cancel"), phrases.nothingToCancel) { onPhrasesChanged(phrases.copy(nothingToCancel = it)) }
        PhraseField(s.t("Повтора ещё не было", "No move to repeat"), phrases.noMoveToRepeat) { onPhrasesChanged(phrases.copy(noMoveToRepeat = it)) }

        if (levelNames.isNotEmpty()) {
            SectionDivider()

            // ── Сложность ────────────────────────────────────────
            val safeLevel = level.coerceIn(1, 5)
            SectionTitle(
                s.t("Уровень движка", "Engine level") +
                    " · ${currentGame.displayName(language)}",
            )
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
                text = s.t(
                    "Уровень применяется к текущей партии сразу и " +
                        "запоминается отдельно для этой игры.",
                    "The level applies to the current game immediately and " +
                        "is remembered separately for each game.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionDivider()

        // ── Бюджет времени ───────────────────────────────────────
        SectionTitle(
            s.t("Бюджет времени хода", "Move time budget") +
                " · ${currentGame.displayName(language)}",
        )
        Text(
            text = s.t("${timeBudgetSeconds.toInt()} сек", "${timeBudgetSeconds.toInt()} s"),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = s.t("1 сек", "1 s"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = s.t("10 сек", "10 s"),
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
            text = s.t(
                "Сколько движок думает над своим ходом. " +
                    "Больше времени — сильнее игра, но дольше ожидание.",
                "How long the engine thinks about its move. " +
                    "More time means stronger play but a longer wait.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SectionDivider()

        // ── Фоновая работа ───────────────────────────────────────
        SectionTitle(s.t("Фоновая работа", "Background work"))
        BatteryOptimizationSetting()

        SectionDivider()

        // ── Обновления ───────────────────────────────────────────
        SectionTitle(s.t("Обновления", "Updates"))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(
                    selected = updateChecksEnabled,
                    role = Role.Checkbox,
                    onClick = { onUpdateChecksEnabledChanged(!updateChecksEnabled) },
                )
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = updateChecksEnabled, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.t(
                    "Проверять обновления при запуске",
                    "Check for updates at launch",
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            text = s.t(
                "Не чаще раза в сутки и только если есть интернет. " +
                    "Если вышла новая версия, приложение пришлёт уведомление.",
                "At most once a day and only when online. " +
                    "If a new version is out, the app sends a notification.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(32.dp))

        Button(
            onClick = { showResetDialog = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(s.t("Сбросить настройки", "Reset settings"))
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(s.t("Сбросить настройки?", "Reset settings?")) },
            text = {
                Text(
                    s.t(
                        "Все настройки вернутся к значениям по умолчанию. " +
                            "Партия и её история останутся без изменений.",
                        "All settings return to their defaults. " +
                            "The game and its history stay unchanged.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetSettings()
                    },
                ) {
                    Text(s.t("Сбросить", "Reset"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(s.t("Отмена", "Cancel"))
                }
            },
        )
    }
}

/**
 * Разрешение на работу в фоне: без него MIUI и другие прошивки могут
 * прибить голосовой сервис при выключенном экране. Показываем текущее
 * состояние двумя вариантами; переключение открывает системные настройки.
 */
@Composable
private fun BatteryOptimizationSetting() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ignoring by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoring = isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Text(
        text = s.t(
            "Не даёт системе выгружать приложение, пока микрофон слушает " +
                "в фоне. Если прослушивание и так не обрывается, менять ничего " +
                "не нужно.",
            "Keeps the system from killing the app while the microphone " +
                "listens in the background. If listening does not drop out, " +
                "nothing needs to be changed.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SettingRadioRow(
        label = s.t("Разрешено", "Allowed"),
        selected = ignoring,
        onClick = {
            runCatching {
                if (ignoring) {
                    context.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    )
                } else {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                }
            }
        },
    )
    SettingRadioRow(
        label = s.t("Не разрешено", "Not allowed"),
        selected = !ignoring,
        onClick = {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                )
            }
        },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = s.t(
            "На Xiaomi/MIUI дополнительно включите автозапуск приложения.",
            "On Xiaomi/MIUI also enable autostart for the app.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

/** Поле реплики: изменение сразу уходит в настройки. */@Composable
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
