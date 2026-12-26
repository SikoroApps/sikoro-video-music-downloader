package com.sikoro.videomusicdownloader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SikoroAmber = Color(0xFFF0A500)
val SikoroAmberSoft = Color(0xFFE5B85B)

private val DarkColors = darkColorScheme(
    primary = SikoroAmber,
    onPrimary = Color(0xFF1A1200),
    primaryContainer = Color(0xFF3A2C00),
    onPrimaryContainer = Color(0xFFFFE3A3),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF001E2B),
    tertiary = Color(0xFF34D399),
    background = Color(0xFF0B0D11),
    onBackground = Color(0xFFF1F3F5),
    surface = Color(0xFF11151D),
    onSurface = Color(0xFFF1F3F5),
    surfaceVariant = Color(0xFF1B222E),
    onSurfaceVariant = Color(0xFF9AA3B2),
    outline = Color(0xFF2A3342),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFB87900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE3A3),
    onPrimaryContainer = Color(0xFF3A2C00),
    secondary = Color(0xFF0B6E99),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF1B7F5C),
    background = Color(0xFFFAF7F0),
    onBackground = Color(0xFF1B1B1B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFF0E9DC),
    onSurfaceVariant = Color(0xFF5C564C),
    outline = Color(0xFFD8CFBF),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF)
)

@Composable
fun SikoroTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
