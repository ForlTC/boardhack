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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.ui.BackArrow

@Composable
fun SettingsScreen(
    seat: Seat,
    onSeatChanged: (Seat) -> Unit,
    ttsEnabled: Boolean,
    onTtsChanged: (Boolean) -> Unit,
    timeBudgetSeconds: Float,
    onTimeBudgetChanged: (Float) -> Unit,
    onBack: () -> Unit,
    onRulesSelected: ((GameRules) -> Unit)? = null,
) {
    BackHandler(onBack = { onBack() })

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
                text = "Настройки",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(48.dp))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Пресеты расстановки
        if (onRulesSelected != null) {
            Text(
                text = "Расстановка:",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            RulesPresets.all().forEach { (name, rules) ->
                TextButton(
                    onClick = { onRulesSelected(rules) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = name,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Сторона по умолчанию
        Text(
            text = "Играть за:",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = seat == Seat.WHITE,
                onClick = { onSeatChanged(Seat.WHITE) },
            )
            Text(
                text = "Белые",
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(16.dp))
            RadioButton(
                selected = seat == Seat.BLACK,
                onClick = { onSeatChanged(Seat.BLACK) },
            )
            Text(
                text = "Чёрные",
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Автоозвучивание
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Озвучивать ходы в наушники",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            Switch(
                checked = ttsEnabled,
                onCheckedChange = onTtsChanged,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Бюджет времени поиска
        Text(
            text = "Бюджет времени хода: ${timeBudgetSeconds.toInt()} сек",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("1 сек", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.weight(1f))
            Text("10 сек", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Slider(
            value = timeBudgetSeconds,
            onValueChange = onTimeBudgetChanged,
            valueRange = 1f..10f,
            steps = 9,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Информация
        androidx.compose.material3.Card(
            modifier = Modifier.fillMaxWidth(),
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "О приложении",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Уголки — помощник для настольной игры «Уголки» (Corners).\n" +
                        "Версия M4: голос, слепой ввод, сохранение партии, настройки.\n" +
                        "Движок работает полностью офлайн.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
