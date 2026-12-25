package com.joebuildsthings.gamedeck.core.frames

import android.content.Context

/** Frames per second over the last second, and the rate of the slowest one percent of frames. */
data class FpsReading(val fps: Float, val lowFps: Float)

/**
 * Reads the real frame rate of a game by asking Android's compositor directly: one Binder call into
 * a private file, with no process launched and no Shizuku needed once access has been granted.
 */
class FpsMeter(private val context: Context) {

    /** True once GameDeck may read frame times. Granted once, through Shizuku or adb. */
    fun isAllowed(): Boolean = false

    /** Null when access is missing or the game has no layer yet. Blocking: never on the main thread. */
    fun read(packageName: String): FpsReading? = null
}
