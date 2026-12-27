package com.joebuildsthings.gamedeck.overlay.panel

import com.joebuildsthings.gamedeck.core.frames.FpsReading
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.core.tune.GameTune

/** Where Boost stands for the game being played. */
data class BoostState(
    val on: Boolean = false,
    val busy: Boolean = false,
    /** Memory that really came free, or null before the first answer. */
    val freedMb: Int? = null,
    /** True on a rooted phone whose CPU now stays at its top clock. */
    val cpuHeld: Boolean = false
)

enum class TuneAccess { Ready, Busy, Unsupported }

/** One line of the History page, ready to draw. */
data class PlayedRow(val day: String, val time: String, val fps: String, val temp: String, val hot: Boolean)

/** Everything the in game panel shows, as one value, so it redraws only when something changed. */
data class PanelState(
    val name: String = "",
    val clock: String = "",
    /** False until the player has granted frame time access. */
    val fpsAllowed: Boolean = false,
    val fps: FpsReading? = null,
    val device: DeviceReading = DeviceReading(),
    val focus: Boolean = false,
    val brightnessLock: Boolean = false,
    val reticle: Boolean = false,
    val boost: BoostState = BoostState(),
    /** Null hides the timer. */
    val timerMs: Long? = null,
    val tune: GameTune = GameTune(),
    val tuneAccess: TuneAccess = TuneAccess.Unsupported,
    val screenWidth: Int = 0,
    val screenHeight: Int = 0,
    val refreshHz: Int = 0,
    val played: List<PlayedRow> = emptyList()
)

/** What the player can do from the panel. Every call arrives on the main thread. */
interface PanelListener {
    fun onClose()
    fun onToggleFocus()
    fun onToggleBrightness()
    fun onToggleReticle()
    fun onToggleBoost()
    fun onToggleTimer()
    fun onResetTimer()
    fun onTune(tune: GameTune)
    /** Opens GameDeck itself. */
    fun onOpenApp()
    /** Opens frame time setup in the lobby. */
    fun onSetUpFps()
    /** Hides GameDeck for this game until the player leaves it. */
    fun onHideForGame()
}

/** How each reading turns into words, sizes and colour. Pure, unit tested. */
object PanelRules {
    const val HOT_C = 43f
    private const val STUTTER_MS = 25f
    private const val FULL_BAR_MS = 50f

    fun isHot(tempC: Float): Boolean = tempC >= HOT_C

    /** A frame that took far longer than its neighbours, which is what the player feels as a stutter. */
    fun isStutter(ms: Float, typicalMs: Float): Boolean = ms > STUTTER_MS && ms > typicalMs * 1.8f

    fun typical(frames: List<Float>): Float = if (frames.isEmpty()) 0f else frames.sorted()[frames.size / 2]

    /** Height of one frame's bar, 0 to 1. A tall bar is a slow frame. */
    fun frameBar(ms: Float): Float = (ms / FULL_BAR_MS).coerceIn(0.06f, 1f)

    /** Whole milliseconds per frame at [fps]. */
    fun frameMs(fps: Float): Int? = if (fps <= 0f) null else Math.round(1000f / fps)

    /** "880 x 396" for a share of the screen. */
    fun size(width: Int, height: Int, percent: Int): String = "${width * percent / 100} x ${height * percent / 100}"

    /** "1.8" from 1840 MHz. */
    fun ghz(mhz: Int): String = "${mhz / 1000}.${mhz % 1000 / 100}"
}
