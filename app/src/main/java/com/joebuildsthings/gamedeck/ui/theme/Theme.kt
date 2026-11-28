package com.joebuildsthings.gamedeck.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CarbonScheme = darkColorScheme(
    primary = BlueFill,
    onPrimary = Color.White,
    secondary = BlueText,
    background = Carbon900,
    onBackground = TextHigh,
    surface = Carbon800,
    onSurface = TextHigh,
    surfaceVariant = Carbon700,
    onSurfaceVariant = TextMid,
    outline = Carbon600,
    error = Danger
)

@Composable
fun GameDeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CarbonScheme,
        typography = GameDeckTypography,
        content = content
    )
}
