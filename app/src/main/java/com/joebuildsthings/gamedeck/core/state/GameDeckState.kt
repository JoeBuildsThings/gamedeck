package com.joebuildsthings.gamedeck.core.state

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.ui.theme.AccentRed
import com.joebuildsthings.gamedeck.ui.theme.AccentRedDim
import com.joebuildsthings.gamedeck.ui.theme.BlazeOrange
import com.joebuildsthings.gamedeck.ui.theme.BlazeOrangeDim
import com.joebuildsthings.gamedeck.ui.theme.CyberCyan
import com.joebuildsthings.gamedeck.ui.theme.CyberCyanDim
import com.joebuildsthings.gamedeck.ui.theme.ElectricBlue
import com.joebuildsthings.gamedeck.ui.theme.ElectricBlueDim
import com.joebuildsthings.gamedeck.ui.theme.SuccessGreen
import com.joebuildsthings.gamedeck.ui.theme.SuccessGreenDim
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HudAccent(
    val title: String,
    val subtitle: String,
    val accent: Color,
    val dimBg: Color
) {
    BLUE("BLUE", "Signature", ElectricBlue, ElectricBlueDim),
    EMERALD("EMERALD", "Low Glare", SuccessGreen, SuccessGreenDim),
    CYAN("CYAN", "High Contrast", CyberCyan, CyberCyanDim),
    CRIMSON("CRIMSON", "Core Red", AccentRed, AccentRedDim),
    BLAZE("BLAZE", "Mecha Orange", BlazeOrange, BlazeOrangeDim)
}

/**
 * HUD sampling profile. We cannot touch CPU governors without root, so the profile
 * controls what we *can* control honestly: telemetry poll cadence (battery cost).
 */
enum class PerfProfile(val title: String, val tagline: String, val pollMs: Long) {
    ECO("ECO", "3.0s poll", 3000L),
    BALANCED("BALANCE", "1.5s poll", 1500L),
    OVERDRIVE("OVERDRIVE", "0.75s poll", 750L)
}

object GameDeckState {
    private val _profile = MutableStateFlow(PerfProfile.BALANCED)
    val profile: StateFlow<PerfProfile> = _profile.asStateFlow()

    fun setProfile(context: Context, newProfile: PerfProfile) {
        _profile.value = newProfile
        GameDeckPrefs.saveProfileName(context, newProfile.name)
    }

    private val _accent = MutableStateFlow(HudAccent.BLUE)
    val accent: StateFlow<HudAccent> = _accent.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private val _crosshairOn = MutableStateFlow(false)
    val crosshairOn: StateFlow<Boolean> = _crosshairOn.asStateFlow()

    private val _dragLocked = MutableStateFlow(false)
    val dragLocked: StateFlow<Boolean> = _dragLocked.asStateFlow()

    fun init(context: Context) {
        val savedAccent = GameDeckPrefs.loadAccentName(context)
        val matched = HudAccent.entries.firstOrNull { it.name == savedAccent }
        if (matched != null) {
            _accent.value = matched
        }
        _dragLocked.value = GameDeckPrefs.isDragLocked(context)
        PerfProfile.entries.firstOrNull { it.name == GameDeckPrefs.loadProfileName(context) }
            ?.let { _profile.value = it }
    }

    fun setAccent(context: Context, newAccent: HudAccent) {
        _accent.value = newAccent
        GameDeckPrefs.saveAccentName(context, newAccent.name)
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
