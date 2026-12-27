package com.joebuildsthings.gamedeck.core.tune

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState

/** Refused: Android answered and said no. Failed: Shizuku gave no answer. */
enum class TuneResult { Applied, NeedsShizuku, NotAGame, Refused, Failed }

/** Reads what `cmd game list-configs` prints. Pure, unit tested with the format of Android 14 to 16. */
object TuneReport {
    private val CUSTOM = Regex("Game Mode:4,[^\\]]*")
    private val SCALING = Regex("Scaling:(-?[0-9.]+)")
    private val FPS = Regex("Fps:([0-9]+)")

    /** True when Android reports exactly [tune] for the game. */
    fun confirms(report: String, tune: GameTune): Boolean {
        val custom = CUSTOM.find(report)?.value
        val scaling = custom?.let { SCALING.find(it) }?.groupValues?.get(1)?.toFloatOrNull()?.takeIf { it > 0f && it < 1f } ?: 1f
        val fps = custom?.let { FPS.find(it) }?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return Math.round(scaling * 100) == tune.resolution && fps == tune.frameCap
    }
}

/**
 * The two levers a phone without root really has: draw a game with fewer pixels, or hold its frame
 * rate. Android itself does the work, so nothing of GameDeck runs for it and the setting survives a
 * restart. Offered from Android 14, where the player's own settings have a mode of their own;
 * before that the same command depends on what each game declares.
 */
object Tuner {
    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun saved(context: Context, packageName: String): GameTune = GameTune.decode(GameDeckPrefs.gameTune(context, packageName))

    /** Saved only when Android confirms it. The command prints success even for apps it ignores. Blocks. */
    fun apply(context: Context, packageName: String, tune: GameTune): TuneResult {
        if (!isSupported || !isGame(context, packageName)) return TuneResult.NotAGame
        if (Shell.state(context) != ShellState.Ready) return TuneResult.NeedsShizuku
        val report = Shell.setGameTune(context, packageName, tune) ?: return TuneResult.Failed
        if (!TuneReport.confirms(report, tune)) {
            // Never leave a half applied request behind; nothing is set after this.
            Shell.setGameTune(context, packageName, GameTune())
            GameDeckPrefs.saveGameTune(context, packageName, GameTune().encode())
            return TuneResult.Refused
        }
        GameDeckPrefs.saveGameTune(context, packageName, tune.encode())
        return TuneResult.Applied
    }

    /** Android tunes only apps that call themselves games, and quietly ignores the rest. */
    fun isGame(context: Context, packageName: String): Boolean = try {
        context.packageManager.getApplicationInfo(packageName, 0).category == ApplicationInfo.CATEGORY_GAME
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
