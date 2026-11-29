package com.joebuildsthings.gamedeck.core.state

import android.content.Context
import android.graphics.Bitmap
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The game currently in front, as seen by the overlay service. */
data class GameSession(
    val packageName: String,
    val label: String,
    val icon: Bitmap?,
    val startedAtMs: Long
)

/** Live detection status, shown in Toolbox so a missed game can be diagnosed. */
data class DetectionStatus(
    val watching: Boolean = false,
    val frontPackage: String? = null,
    val frontIsGame: Boolean = false
)

object GameDeckState {
    /** Sampling interval while a game is open. One second keeps rings live at negligible cost. */
    const val SAMPLE_MS = 1000L

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _autoDetect = MutableStateFlow(false)
    val autoDetect: StateFlow<Boolean> = _autoDetect.asStateFlow()

    private val _crosshairOn = MutableStateFlow(false)
    val crosshairOn: StateFlow<Boolean> = _crosshairOn.asStateFlow()

    private val _handleLeft = MutableStateFlow(false)
    val handleLeft: StateFlow<Boolean> = _handleLeft.asStateFlow()

    private val _detection = MutableStateFlow(DetectionStatus())
    val detection: StateFlow<DetectionStatus> = _detection.asStateFlow()

    fun init(context: Context) {
        _autoDetect.value = GameDeckPrefs.isAutoDetect(context)
        _handleLeft.value = GameDeckPrefs.isHandleLeft(context)
    }

    fun setAutoDetect(context: Context, enabled: Boolean) {
        _autoDetect.value = enabled
        GameDeckPrefs.setAutoDetect(context, enabled)
    }

    fun setHandleLeft(context: Context, left: Boolean) {
        _handleLeft.value = left
        GameDeckPrefs.setHandleLeft(context, left)
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
        if (!running) _detection.value = DetectionStatus()
    }

    fun setDetection(status: DetectionStatus) {
        _detection.value = status
    }

    fun setCrosshair(enabled: Boolean) {
        _crosshairOn.value = enabled
    }
}

/** In game stopwatch. Lives outside the sidebar UI so closing the panel does not reset it. */
object Stopwatch {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var accumulatedMs = 0L
    private var startedAtMs = 0L

    fun elapsedMs(nowMs: Long): Long =
        accumulatedMs + if (_running.value) (nowMs - startedAtMs).coerceAtLeast(0L) else 0L

    fun toggle(nowMs: Long) {
        if (_running.value) {
            accumulatedMs += (nowMs - startedAtMs).coerceAtLeast(0L)
            _running.value = false
        } else {
            startedAtMs = nowMs
            _running.value = true
        }
    }

    fun reset() {
        accumulatedMs = 0L
        startedAtMs = 0L
        _running.value = false
    }
}
