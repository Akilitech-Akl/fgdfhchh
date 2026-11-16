package com.akilitech.discipline.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0F1222)
val Card1 = Color(0xFF181C30)
val Card2 = Color(0xFF22273F)
val Accent = Color(0xFFF5B841)
val Good = Color(0xFF4CD99A)
val Danger = Color(0xFFFF6B6B)
val Muted = Color(0xFF9AA0B8)
val Ink = Color(0xFFEDEFF7)

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF2A1E00),
    primaryContainer = Color(0xFF3A2F12),
    onPrimaryContainer = Accent,
    secondary = Good,
    onSecondary = Color(0xFF00281A),
    secondaryContainer = Color(0xFF173A2C),
    onSecondaryContainer = Good,
    background = Bg,
    onBackground = Ink,
    surface = Bg,
    onSurface = Ink,
    surfaceVariant = Card2,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Bg,
    surfaceContainerLow = Card1,
    surfaceContainer = Card1,
    surfaceContainerHigh = Card2,
    surfaceContainerHighest = Card2,
    outline = Color(0xFF3A405C),
    outlineVariant = Color(0xFF2A2F48),
    error = Danger,
)

@Composable
fun DisciplineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
