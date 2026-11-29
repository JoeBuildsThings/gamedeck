package com.joebuildsthings.gamedeck.core.state

import android.content.Context
import android.graphics.Bitmap
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How often the sidebar samples the device. CPU governors cannot be changed without root,
 * so this controls what the app can honestly control: polling cadence and its battery cost.
 */
enum class PerfProfile(val label: String, val pollMs: Long) {
    ECO("Eco", 3000L),
    BALANCED("Balanced", 1500L),
    FAST("Fast", 750L)
}

/** The game currently in front, as seen by the overlay service. */
data class GameSession(
    val packageName: String,
    val label: String,
    val icon: Bitmap?,
    val startedAtMs: Long
)

object GameDeckState {
    private val _profile = MutableStateFlow(PerfProfile.BALANCED)
    val profile: StateFlow<PerfProfile> = _profile.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _autoDetect = MutableStateFlow(false)
    val autoDetect: StateFlow<Boolean> = _autoDetect.asStateFlow()

    private val _crosshairOn = MutableStateFlow(false)
    val crosshairOn: StateFlow<Boolean> = _crosshairOn.asStateFlow()

    private val _handleLeft = MutableStateFlow(false)
    val handleLeft: StateFlow<Boolean> = _handleLeft.asStateFlow()

    fun init(context: Context) {
        PerfProfile.entries.firstOrNull { it.name == GameDeckPrefs.loadProfileName(context) }
            ?.let { _profile.value = it }
        _autoDetect.value = GameDeckPrefs.isAutoDetect(context)
        _handleLeft.value = GameDeckPrefs.isHandleLeft(context)
    }

    fun setProfile(context: Context, newProfile: PerfProfile) {
        _profile.value = newProfile
        GameDeckPrefs.saveProfileName(context, newProfile.name)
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
