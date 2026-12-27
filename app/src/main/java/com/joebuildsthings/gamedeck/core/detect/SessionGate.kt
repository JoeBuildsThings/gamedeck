package com.joebuildsthings.gamedeck.core.detect

/** What the overlay service should do after one detection tick. */
sealed interface GateChange {
    data object None : GateChange
    data class Start(val packageName: String) : GateChange
    data class Switch(val packageName: String) : GateChange
    data object End : GateChange
}

/**
 * Decides when a game session starts and ends from the app in front. Pure and unit tested.
 *
 * * System UI (notification shade, volume panel) and GameDeck itself never end a session.
 * * Any other app must stay in front for [lossMs] before the session ends, so a permission dialog
 *   or a quick glance away does not tear the panel down.
 * * A game the player hid the panel for stays ignored until another app comes to the front.
 */
class SessionGate(
    private val ownPackage: String,
    private val lossMs: Long = DEFAULT_LOSS_MS
) {
    private var awaySince: Long? = null
    private var dismissed: String? = null

    /** True while another app is in front but the session has not ended yet. */
    val isUnsure: Boolean get() = awaySince != null

    fun onFront(front: String, isGame: Boolean, current: String?, nowMs: Long): GateChange {
        if (front in TRANSIENT_PACKAGES || front == ownPackage) return GateChange.None
        if (front != dismissed) dismissed = null
        if (isGame && front == current) {
            awaySince = null
            return GateChange.None
        }
        if (isGame && front != dismissed) {
            awaySince = null
            return if (current == null) GateChange.Start(front) else GateChange.Switch(front)
        }
        if (current == null) return GateChange.None
        val since = awaySince ?: nowMs.also { awaySince = it }
        if (nowMs - since < lossMs) return GateChange.None
        awaySince = null
        return GateChange.End
    }

    /** The player hid the panel for this game; do not bring it back until they leave. */
    fun dismiss(packageName: String) {
        dismissed = packageName
        awaySince = null
    }

    companion object {
        const val DEFAULT_LOSS_MS = 3_000L
        val TRANSIENT_PACKAGES = setOf("com.android.systemui")
    }
}
