package com.joebuildsthings.gamedeck.core.recovery

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.perf.BatterySaver
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellPolicy

/** Puts back system settings that a killed process left changed. */
object Recovery {
    private const val TAG = "GameDeckRecovery"

    /** Overlay process only: it is the one that changes these, so it knows which are in use. */
    fun restoreLocalSettings(context: Context) {
        FocusMode.recoverStale(context)
        BrightnessLock.recoverStale(context)
        BatterySaver.recoverStale(context)
    }

    /** True when a setting the overlay changed still waits to be put back. */
    fun hasLocalLeftovers(context: Context): Boolean =
        GameDeckPrefs.restoreDnd(context) != null || GameDeckPrefs.restoreBrightness(context) != null ||
            GameDeckPrefs.restoreBatterySaver(context)

    /**
     * Versions up to 0.7.1 forced the highest refresh rate and a game mode, and may have been killed
     * before undoing it. Call when Shizuku is ready. Each part is cleared only once it is back. Blocks.
     */
    fun restoreOldBoost(context: Context) {
        GameDeckPrefs.restoreRefresh(context)?.let { original ->
            val min = put(context, ShellPolicy.MIN_REFRESH_RATE, original.min)
            val peak = put(context, ShellPolicy.PEAK_REFRESH_RATE, original.peak)
            if (min && peak) GameDeckPrefs.clearRestoreRefresh(context) else Log.w(TAG, "Refresh rate not restored yet; will retry")
        }
        GameDeckPrefs.restoreGamePackage(context)?.let { game ->
            if (!isInstalled(context, game) || Shell.resetGameMode(context, game)) GameDeckPrefs.clearRestoreGamePackage(context)
        }
    }

    private fun put(context: Context, key: String, original: String?): Boolean =
        when (val plan = RestoreRules.planSetting(original)) {
            is SettingRestore.Put -> Shell.putSystemSetting(context, key, plan.value)
            SettingRestore.Delete -> Shell.deleteSystemSetting(context, key)
        }

    private fun isInstalled(context: Context, packageName: String): Boolean = try {
        context.packageManager.getApplicationInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
