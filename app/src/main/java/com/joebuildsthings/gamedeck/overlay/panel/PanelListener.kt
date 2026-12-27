package com.joebuildsthings.gamedeck.overlay.panel

import com.joebuildsthings.gamedeck.core.tune.GameTune

/** Actions exposed by the in game panel. All callbacks are delivered on the main thread. */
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
