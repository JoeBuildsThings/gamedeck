package com.joebuildsthings.gamedeck.overlay.panel

/** One place for every panel measurement, in dp. Pure, unit tested. */
object PanelLayout {
    const val WIDTH = 312f
    const val PADDING = 7f
    const val GAP = 5f
    const val FPS_WIDTH = 138f
    const val TILE_HEIGHT = 66f
    const val BUTTON_HEIGHT = 50f
    const val PANEL_RADIUS = 22f
    const val TILE_RADIUS = 16f
    const val BUTTONS = 6
    const val HEIGHT = PADDING * 2 + TILE_HEIGHT * 2 + GAP * 2 + BUTTON_HEIGHT

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    val fps = Box(PADDING, PADDING, PADDING + FPS_WIDTH, PADDING + TILE_HEIGHT * 2 + GAP)

    /** The four readings, row by row. */
    fun reading(index: Int): Box {
        val start = fps.right + GAP
        val width = (WIDTH - PADDING - start - GAP) / 2
        val left = start + (index % 2) * (width + GAP)
        val top = PADDING + (index / 2) * (TILE_HEIGHT + GAP)
        return Box(left, top, left + width, top + TILE_HEIGHT)
    }

    /**
     * Buttons own the space around them too: each touch area reaches halfway into the gaps, so
     * there is nothing to miss between two of them.
     */
    fun button(index: Int): Box {
        val step = (WIDTH - PADDING * 2 + GAP) / BUTTONS
        val left = PADDING - GAP / 2 + index * step
        val top = fps.bottom + GAP / 2
        return Box(left, top, left + step, top + BUTTON_HEIGHT + GAP)
    }
}
