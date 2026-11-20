package com.joebuildsthings.gamedeck.core.state

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.ui.theme.AccentRed
import com.joebuildsthings.gamedeck.ui.theme.AccentRedDim
import com.joebuildsthings.gamedeck.ui.theme.CyberCyan
import com.joebuildsthings.gamedeck.ui.theme.CyberCyanDim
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
    EMERALD("EMERALD", "Low Glare", SuccessGreen, SuccessGreenDim),
    CYAN("CYAN", "High Contrast", CyberCyan, CyberCyanDim),
    CRIMSON("CRIMSON", "Alert Red", AccentRed, AccentRedDim)
}

object GameDeckState {
    private val _accent = MutableStateFlow(HudAccent.CYAN)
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
