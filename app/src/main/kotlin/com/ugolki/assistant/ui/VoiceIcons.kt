package com.ugolki.assistant.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameMenuItem

private val VoiceButtonBackground = Color(0xFF0E0E0E)

/** Микрофон: белая иконка на тёмной кнопке, перечёркнутая — выключен. */
@Composable
fun MicIcon(
    listening: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val s = LocalStrings.current
    VoiceToggleButton(
        on = enabled,
        contentDescription = if (enabled) {
            s.t("Выключить микрофон", "Turn off microphone")
        } else {
            s.t("Включить микрофон", "Turn on microphone")
        },
        onTint = if (listening) MaterialTheme.colorScheme.primary else Color.White,
        onClick = onClick,
    ) {
        Icon(
            imageVector = if (enabled) Icons.Filled.Mic else Icons.Filled.MicOff,
            contentDescription = null,
            modifier = Modifier.size(30.dp),
            tint = if (enabled) {
                if (listening) MaterialTheme.colorScheme.primary else Color.White
            } else {
                Color.White.copy(alpha = 0.9f)
            },
        )
    }
}

/** Динамик: белая иконка на тёмной кнопке, перечёркнутая — выключен. */
@Composable
fun SpeakerIcon(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val s = LocalStrings.current
    VoiceToggleButton(
        on = enabled,
        contentDescription = if (enabled) {
            s.t("Выключить озвучку", "Turn off speech")
        } else {
            s.t("Включить озвучку", "Turn on speech")
        },
        onTint = Color.White,
        onClick = onClick,
    ) {
        Icon(
            imageVector = if (enabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = null,
            modifier = Modifier.size(30.dp),
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.9f),
        )
    }
}

/** Кнопка запуска слепого ввода: две вертикальные полосы, как на образце. */
@Composable
fun BlindInputIcon(onClick: () -> Unit) {
    val s = LocalStrings.current
    VoiceToggleButton(
        on = true,
        contentDescription = s.t("Невидимый ввод", "Invisible input"),
        onTint = Color.White,
        onClick = onClick,
    ) {
        Canvas(modifier = Modifier.size(30.dp)) {
            val barWidth = 6.dp.toPx()
            val gap = 3.dp.toPx()
            val height = size.height * 0.6f
            val y = (size.height - height) / 2f
            val total = barWidth * 2 + gap
            val x0 = (size.width - total) / 2f
            // Острые углы без скругления, полосы ближе друг к другу.
            drawRect(
                color = Color.White,
                topLeft = Offset(x0, y),
                size = Size(barWidth, height),
            )
            drawRect(
                color = Color.White,
                topLeft = Offset(x0 + barWidth + gap, y),
                size = Size(barWidth, height),
            )
        }
    }
}

@Composable
private fun VoiceToggleButton(
    on: Boolean,
    contentDescription: String,
    onTint: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(VoiceButtonBackground)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

/**
 * Шапка экрана: тонкая острая стрелка назад слева, заголовок по центру.
 */
@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clickable(onClick = onBack)
                .padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            BackChevron()
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/**
 * Тонкая стрелка выпадающего списка. В отличие от [Icons.Filled.ArrowDropDown]
 * это контур с острым углом 90°, а не заливка с круглыми концами.
 *
 * Стрелка нарисована всегда остриём вниз (список свёрнут), а поворот
 * делается анимацией: при открытии списка она плавно поворачивается по
 * часовой стрелке на 180° и показывает вверх.
 */
@Composable
fun ThinChevron(open: Boolean, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
    val angle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "chevron",
    )
    Box(
        modifier = modifier
            .size(18.dp)
            .rotate(angle),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            // Полуширина равна полувысоте — острый угол 90°.
            val half = size.minDimension * 0.389f
            val tipY = cy + half
            val endY = cy - half
            val thickness = 2.4.dp.toPx()
            // Внутренний контур ленты: сдвиг по нормали к сторонам угла.
            val shift = thickness * 0.7071f
            val tipShift = thickness * 1.4142f
            drawPath(
                path = Path().apply {
                    moveTo(cx - half, endY)
                    lineTo(cx, tipY)
                    lineTo(cx + half, endY)
                    lineTo(cx + half - shift, endY + shift)
                    lineTo(cx, tipY - tipShift)
                    lineTo(cx - half + shift, endY + shift)
                    close()
                },
                color = color,
            )
        }
    }
}

/** Кнопки выбора игры одной строкой: выбранная залита, остальные с обводкой. */
@Composable
fun GameSwitchRow(
    items: List<GameMenuItem>,
    selected: GameId,
    onSelect: (GameId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val isSelected = item.id == selected
            val available = item.available
            val label = if (available) {
                item.displayName
            } else {
                s.t("${item.displayName} (скоро)", "${item.displayName} (soon)")
            }
            // Название умещается целиком: узкие отступы, одна строка, размер
            // текста как у обычной кнопки Material.
            val padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            if (isSelected) {
                Button(
                    onClick = { onSelect(item.id) },
                    modifier = Modifier.weight(1f),
                    enabled = available,
                    contentPadding = padding,
                ) {
                    Text(text = label, maxLines = 1, softWrap = false)
                }
            } else {
                OutlinedButton(
                    onClick = { onSelect(item.id) },
                    modifier = Modifier.weight(1f),
                    enabled = available,
                    contentPadding = padding,
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                        color = if (available) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        },
                    )
                }
            }
        }
    }
}

/** Стрелочка назад: тонкий острый шеврон без подложки, как на образце. */
@Composable
fun BackArrow(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        BackChevron()
    }
}

@Composable
private fun BackChevron() {
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        // Остриё слева — стрелка указывает назад, влево.
        val topX = size.width - 4.dp.toPx()
        val midX = 4.dp.toPx()
        val top = Offset(topX, size.height * 0.12f)
        val corner = Offset(midX, size.height / 2f)
        val bottom = Offset(topX, size.height * 0.88f)
        drawPath(
            path = Path().apply {
                moveTo(top.x, top.y)
                lineTo(corner.x, corner.y)
                lineTo(bottom.x, bottom.y)
            },
            color = color,
            style = stroke,
        )
    }
}
