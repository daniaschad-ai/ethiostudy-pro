package com.ethiostudy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Cream = Color(0xFFF7F0DF)
val Panel = Color(0xFFFFFDF7)
val Ink = Color(0xFF1E1C1A)
val Accent = Color(0xFF2563EB)
val AccentGreen = Color(0xFF1F9D55)
val AccentGold = Color(0xFFE89B12)

private val SketchbookColors = lightColorScheme(
    background = Cream,
    surface = Panel,
    onBackground = Ink,
    onSurface = Ink,
    primary = Accent,
    secondary = AccentGreen,
)

@Composable
fun SketchbookTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SketchbookColors, content = content)
}

