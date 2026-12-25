package com.joebuildsthings.gamedeck.overlay.panel

import android.graphics.Bitmap
import com.joebuildsthings.gamedeck.core.frames.FpsReading
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.core.tune.GameTune

/** Everything the in game panel shows, as one value, so it redraws only when something changed. */
data class PanelState(
    val title: String = "",
    val icon: Bitmap? = null,
    val playedMs: Long = 0L,
    /** False until the player has granted frame time access. */
    val fpsAllowed: Boolean = false,
    val fps: FpsReading? = null,
    /** One value per second, newest last, at most [HISTORY]. */
    val fpsHistory: List<Float> = emptyList(),
    val device: DeviceReading = DeviceReading(),
    val tune: GameTune = GameTune(),
    val focus: Boolean = false,
    val brightnessLock: Boolean = false,
    val reticle: Boolean = false,
    val timerRunning: Boolean = false,
    /** Null hides the timer. */
    val timerMs: Long? = null
) {
    companion object {
        const val HISTORY = 60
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
    fun onSwapSide()
    /** Opens this game's settings in the lobby. */
    fun onTune()
    /** Opens frame time setup in the lobby. */
    fun onSetUpFps()
    /** Hides GameDeck for this game until the player leaves it. */
    fun onExitGame()
}
