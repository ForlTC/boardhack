package com.ugolki.assistant.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// Приложение всегда тёмное: за физической доской экран смотрит в потолок,
// и светлые темы MIUI принудительно затемняет криво — текст остаётся чёрным.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFC107),
    onPrimary = Color(0xFF231A00),
    secondary = Color(0xFF80CBC4),
    background = Color(0xFF141210),
    onBackground = Color(0xFFE8E3DB),
    surface = Color(0xFF211D19),
    onSurface = Color(0xFFE8E3DB),
    surfaceVariant = Color(0xFF2C2723),
    onSurfaceVariant = Color(0xFFBDB5A9),
    outline = Color(0xFF8A8378),
    outlineVariant = Color(0xFF3C3730),
    error = Color(0xFFFFB4AB),
)

@Composable
fun UgolkiTheme(content: @Composable () -> Unit) {
    // Цвет текста по умолчанию: без Surface в корне LocalContentColor
    // остаётся чёрным, из-за чего все тексты без явного цвета были чёрными.
    CompositionLocalProvider(LocalContentColor provides DarkColors.onBackground) {
        MaterialTheme(
            colorScheme = DarkColors,
            content = content,
        )
    }
}
