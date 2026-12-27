package com.joebuildsthings.gamedeck.overlay.panel

/** One place for every panel measurement, in dp. Pure, unit tested. */
object PanelLayout {
    const val WIDTH = 330f
    const val HEIGHT = 346f
    const val RAIL = 78f
    const val CUT = 16f
    private const val LEFT = 92f
    private const val RIGHT = 318f
    private const val TILE_STEP = 61f
    private const val ROW = 44f
    const val TILES = 4
    const val PAGES = 4

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    val header = Box(LEFT, 4f, RIGHT, 28f)

    fun rail(index: Int): Box = Box(0f, 8f + index * 82f, RAIL, 8f + (index + 1) * 82f)

    /** Touch areas meet halfway, so there is nothing to miss between two tools. */
    fun tile(index: Int): Box {
        val left = 116f - TILE_STEP / 2 + index * TILE_STEP
        return Box(left, 28f, left + TILE_STEP, 100f)
    }

    val maxFps = Box(LEFT, 106f, RIGHT, 160f)
    val live = Box(LEFT, 164f, RIGHT, 284f)
    val bottomRow = Box(LEFT, 294f, RIGHT, 294f + ROW)

    val resolution = Box(LEFT, 34f, RIGHT, 88f)
    val maxFpsAlone = Box(LEFT, 100f, RIGHT, 154f)
    val facts = Box(LEFT, 170f, RIGHT, 260f)

    fun row(index: Int): Box = Box(LEFT, 34f + index * ROW, RIGHT, 34f + (index + 1) * ROW)

    val history = Box(LEFT, 34f, RIGHT, 334f)

    /** Shrinks the panel on screens that are lower than it is tall. */
    fun scale(screenHeightDp: Float): Float = ((screenHeightDp - 8f) / HEIGHT).coerceIn(0.6f, 1f)
}
