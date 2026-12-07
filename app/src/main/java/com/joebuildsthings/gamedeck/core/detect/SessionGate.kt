package com.joebuildsthings.gamedeck.core.detect

/** What the overlay service should do after one detection tick. */
sealed interface GateChange {
    data object None : GateChange
    data class Start(val packageName: String) : GateChange
    data class Switch(val packageName: String) : GateChange
    data object End : GateChange
}

/**
 * Decides when a game session starts and ends from the app in front, once per tick.
 * Pure and unit tested.
 *
 * * System UI (notification shade, volume panel) and GameDeck itself never end a session.
 * * Any other app must stay in front for [lossTicks] ticks in a row before the session ends,
 *   so a permission dialog or a quick glance away does not tear the sidebar down.
 * * A game the user exited the sidebar for stays ignored until another app comes to the front.
 */
class SessionGate(
    private val ownPackage: String,
    private val lossTicks: Int = DEFAULT_LOSS_TICKS
) {
    private var misses = 0
    private var dismissed: String? = null

    fun onFront(front: String, isGame: Boolean, current: String?): GateChange {
        if (front in TRANSIENT_PACKAGES || front == ownPackage) return GateChange.None
        if (front != dismissed) dismissed = null
        if (isGame && front == current) {
            misses = 0
            return GateChange.None
        }
        if (isGame && front != dismissed) {
            misses = 0
            return if (current == null) GateChange.Start(front) else GateChange.Switch(front)
        }
        if (current == null) return GateChange.None
        misses++
        if (misses < lossTicks) return GateChange.None
        misses = 0
        return GateChange.End
    }

    /** The user closed the sidebar for this game; do not reopen it until they leave. */
    fun dismiss(packageName: String) {
        dismissed = packageName
        misses = 0
    }

    companion object {
        const val DEFAULT_LOSS_TICKS = 3
        val TRANSIENT_PACKAGES = setOf("com.android.systemui")
    }
}
