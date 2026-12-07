package com.joebuildsthings.gamedeck.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalGameDeckType = staticCompositionLocalOf { GameDeckType() }

/**
 * GameDeck's whole theme: one dark palette (top level tokens in Color.kt) and one type scale,
 * provided through a single CompositionLocal. No Material dependency.
 */
@Composable
fun GameDeckTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGameDeckType provides GameDeckType(), content = content)
}

object GameDeckTheme {
    val type: GameDeckType
        @Composable
        @ReadOnlyComposable
        get() = LocalGameDeckType.current
}
