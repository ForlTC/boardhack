package com.ugolki.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI

/** Микрофон: цветной — слушает/готов, серый с перечёркиванием — выключен. */
@Composable
fun MicIcon(
    listening: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color = when {
        listening -> MaterialTheme.colorScheme.primary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.error
    }
    val symbol = if (listening) "🎤" else if (enabled) "🎙️" else "🔇"
    IconButton(onClick = onClick, enabled = true) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol,
                fontSize = 20.sp,
                color = color,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Динамик: цветной — включён, серый с крестиком — выключен. */
@Composable
fun SpeakerIcon(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.error
    val symbol = if (enabled) "🔊" else "🔇"
    IconButton(onClick = onClick, enabled = true) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol,
                fontSize = 20.sp,
                color = color,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Стрелочка назад: острая, под углом 50 градусов к стволу, цветная по теме. */
@Composable
fun BackArrow(onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    IconButton(onClick = onClick) {
        Box(modifier = Modifier.size(24.dp)) {
            Text(
                text = "◀",
                fontSize = 24.sp,
                color = color,
            )
        }
    }
}
