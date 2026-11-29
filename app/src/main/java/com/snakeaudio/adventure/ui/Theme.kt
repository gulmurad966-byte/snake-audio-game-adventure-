package com.snakeaudio.adventure.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.snakeaudio.adventure.settings.ThemeMode

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9BE070), onPrimary = Color(0xFF0E1A0A),
    secondary = Color(0xFF6FB84A), onSecondary = Color(0xFF0E1A0A),
    background = Color(0xFF0E1A0A), onBackground = Color(0xFFC6F0A8),
    surface = Color(0xFF14240F), onSurface = Color(0xFF9BE070),
    surfaceVariant = Color(0xFF1E3318), onSurfaceVariant = Color(0xFFC6F0A8)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2E4A1E), onPrimary = Color(0xFFC8E0A8),
    secondary = Color(0xFF45663A), onSecondary = Color(0xFFC8E0A8),
    background = Color(0xFFC8E0A8), onBackground = Color(0xFF1B2A12),
    surface = Color(0xFFB8D498), onSurface = Color(0xFF1B2A12),
    surfaceVariant = Color(0xFFAECB8C), onSurfaceVariant = Color(0xFF1B2A12)
)

@Composable
fun SnakeTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}
