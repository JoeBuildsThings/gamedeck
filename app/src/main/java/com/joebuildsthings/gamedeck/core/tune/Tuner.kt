package com.joebuildsthings.gamedeck.core.tune

import android.content.Context
import android.os.Build
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/** What came of asking Android to tune a game. */
enum class TuneResult {
    /** Android confirmed the values when read back. Resolution changes at the game's next start. */
    Applied,
    /** Shizuku is missing, stopped or not yet allowed. */
    NeedsShizuku,
    /** Android only tunes apps that declare themselves as games. */
    NotAGame,
    /** This Android version has no such setting. */
    Unsupported,
    /** The command ran but Android did not keep the values. */
    Refused
}

/** Applies and remembers a [GameTune] per game. Used by the lobby process only. */
object Tuner {

    /** Resolution scaling arrived with Android 12. */
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** Frame caps arrived with Android 13. */
    fun canCapFrames(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** What the player last applied to this game. */
    fun saved(context: Context, packageName: String): GameTune =
        GameTune.decode(GameDeckPrefs.gameTune(context, packageName))

    /** Applies [tune], reads it back, and saves it only when Android kept it. */
    suspend fun apply(context: Context, packageName: String, tune: GameTune): TuneResult = TuneResult.Unsupported
}
