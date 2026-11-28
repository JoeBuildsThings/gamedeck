package com.joebuildsthings.gamedeck.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/**
 * One easing curve and two durations for the whole app. Motion only confirms a change
 * (a value updated, a selection moved, a panel opened); nothing loops or bounces.
 */
object Motion {
    val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val SHORT = 160
    const val MEDIUM = 240

    fun <T> short(): TweenSpec<T> = tween(SHORT, easing = Easing)
    fun <T> medium(): TweenSpec<T> = tween(MEDIUM, easing = Easing)
}
