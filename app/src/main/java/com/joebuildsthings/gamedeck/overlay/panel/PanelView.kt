package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.widget.FrameLayout

/**
 * The in game panel, built from a few plain Views that draw themselves with Canvas. No Compose, no
 * GPU context: it costs the game a small buffer and one redraw a second of the numbers that changed.
 */
@SuppressLint("ViewConstructor")
class PanelView(
    context: Context,
    private val dockLeft: Boolean,
    private val listener: PanelListener
) : FrameLayout(context) {

    /** Shows [state]. Cheap when nothing changed. Main thread only. */
    fun show(state: PanelState) = Unit
}
