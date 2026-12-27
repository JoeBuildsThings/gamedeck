package com.joebuildsthings.gamedeck.overlay.panel

import com.joebuildsthings.gamedeck.core.frames.FpsReading
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading

/** Everything the in game panel shows, as one value, so it redraws only when something changed. */
data class PanelState(
    /** False until the player has granted frame time access. */
    val fpsAllowed: Boolean = false,
    val fps: FpsReading? = null,
    /** One value per second, newest last, at most [HISTORY]. */
    val fpsHistory: List<Float> = emptyList(),
    val device: DeviceReading = DeviceReading(),
    val focus: Boolean = false,
    val brightnessLock: Boolean = false,
    val reticle: Boolean = false,
    /** Null hides the timer. */
    val timerMs: Long? = null
) {
    companion object {
        const val HISTORY = 24
    }
}

/** What the player can do from the panel. Every call arrives on the main thread. */
interface PanelListener {
    fun onClose()
    fun onToggleFocus()
    fun onToggleBrightness()
    fun onToggleReticle()
    fun onToggleTimer()
    fun onResetTimer()
    /** Opens this game's settings in the lobby. */
    fun onGameSettings()
    /** Opens frame time setup in the lobby. */
    fun onSetUpFps()
    /** Hides GameDeck for this game until the player leaves it. */
    fun onHideForGame()
}

/** How each reading turns into words and colour. Pure, unit tested. */
object PanelRules {
    const val HOT_C = 43f
    private const val VERY_LOW_FPS = 28f
    private const val DROP = 0.75f

    /** True when the game runs far below what it managed moments ago, or too low to feel smooth. */
    fun isFpsLow(fps: Float, history: List<Float>): Boolean {
        val best = history.maxOrNull() ?: fps
        return fps < VERY_LOW_FPS || fps < best * DROP
    }

    fun isHot(tempC: Float): Boolean = tempC >= HOT_C

    /** Height of one bar, 0 to 1. The scale never drops under 60, so a slow game looks slow. */
    fun bar(fps: Float, history: List<Float>): Float {
        val top = maxOf(60f, history.maxOrNull() ?: 0f)
        return (fps / top).coerceIn(0f, 1f)
    }

    /** "1.8" from 1840 MHz. */
    fun ghz(mhz: Int): String = "${mhz / 1000}.${mhz % 1000 / 100}"
}
