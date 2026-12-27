package com.joebuildsthings.gamedeck.core.detect

/**
 * How long to wait before looking at the app in front again. Each look wakes the phone's system
 * process, so GameDeck looks often only when something is about to change. Pure, unit tested.
 */
object WatchPace {
    const val IDLE_MS = 3_000L
    const val IN_GAME_MS = 5_000L
    const val UNSURE_MS = 1_000L
    const val LAUNCHING_MS = 500L
    /** How long after a lobby launch the game is expected any moment. */
    const val LAUNCH_WINDOW_MS = 10_000L

    fun next(inGame: Boolean, unsure: Boolean, sinceLaunchMs: Long?): Long = when {
        unsure -> UNSURE_MS
        inGame -> IN_GAME_MS
        sinceLaunchMs != null && sinceLaunchMs in 0..LAUNCH_WINDOW_MS -> LAUNCHING_MS
        else -> IDLE_MS
    }
}
