package com.joebuildsthings.gamedeck.overlay.panel

import android.annotation.SuppressLint
import android.content.Context
import android.view.View

/** The closed panel: a small tab on the screen edge. It never redraws while a game runs. */
@SuppressLint("ViewConstructor")
class TabView(
    context: Context,
    private val onLeft: Boolean,
    private val listener: Listener
) : View(context) {

    interface Listener {
        fun onOpen()
        /** The player is moving the tab along the edge by [dy] pixels. */
        fun onDrag(dy: Int)
        fun onDragEnd()
    }
}
