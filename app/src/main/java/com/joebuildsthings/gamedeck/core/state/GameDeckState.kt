package com.joebuildsthings.gamedeck.core.state

import android.content.Context
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How often the HUD samples the device. CPU governors cannot be changed without root,
 * so this controls what the app can honestly control: polling cadence and its battery cost.
 */
enum class PerfProfile(val label: String, val pollMs: Long) {
    ECO("Eco", 3000L),
    BALANCED("Balanced", 1500L),
    FAST("Fast", 750L)
}

object GameDeckState {
    private val _profile = MutableStateFlow(PerfProfile.BALANCED)
    val profile: StateFlow<PerfProfile> = _profile.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private val _crosshairOn = MutableStateFlow(false)
    val crosshairOn: StateFlow<Boolean> = _crosshairOn.asStateFlow()

    private val _dragLocked = MutableStateFlow(false)
    val dragLocked: StateFlow<Boolean> = _dragLocked.asStateFlow()

    fun init(context: Context) {
        _dragLocked.value = GameDeckPrefs.isDragLocked(context)
        PerfProfile.entries.firstOrNull { it.name == GameDeckPrefs.loadProfileName(context) }
            ?.let { _profile.value = it }
    }

    fun setProfile(context: Context, newProfile: PerfProfile) {
        _profile.value = newProfile
        GameDeckPrefs.saveProfileName(context, newProfile.name)
    }

    fun setOverlayRunning(running: Boolean) {
        _overlayRunning.value = running
    }

    fun setCrosshair(enabled: Boolean) {
        _crosshairOn.value = enabled
    }

    fun setDragLocked(context: Context, locked: Boolean) {
        _dragLocked.value = locked
        GameDeckPrefs.setDragLocked(context, locked)
    }
}
