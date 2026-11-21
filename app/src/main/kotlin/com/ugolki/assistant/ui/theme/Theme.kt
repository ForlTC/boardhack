package com.ugolki.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFC107),
    onPrimary = Color(0xFF231A00),
    secondary = Color(0xFF80CBC4),
    background = Color(0xFF141210),
    surface = Color(0xFF211D19),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6D4C41),
    secondary = Color(0xFF00695C),
    background = Color(0xFFFAF7F2),
    surface = Color(0xFFFFFBF5),
)

@Composable
fun UgolkiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
