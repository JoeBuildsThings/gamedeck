package com.joebuildsthings.gamedeck.core.perf

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display
import com.joebuildsthings.gamedeck.core.recovery.RefreshOriginal
import com.joebuildsthings.gamedeck.core.recovery.RestoreRules
import com.joebuildsthings.gamedeck.core.recovery.SettingRestore
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellPolicy
import com.joebuildsthings.gamedeck.shell.ShellState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * Real performance changes, through Shizuku: maximum refresh rate, performance game mode and
 * background cleanup. The user's settings are saved to storage first and restored when the
 * game closes, or on the next start if the process was killed. One mutex orders every apply,
 * restore and recovery, so fast game switching cannot interleave them.
 * Results depend on the phone; a normal app cannot change CPU or GPU clocks at all.
 */
object Boost {
    private const val TAG = "GameDeckBoost"

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val mutex = Mutex()

    suspend fun apply(context: Context, packageName: String): Boolean = mutex.withLock {
        if (Shell.state.value != ShellState.Ready) return@withLock false
        // Undo anything still applied, so the snapshot below holds the user's real values.
        if (!restoreLocked(context)) return@withLock false
        if (!snapshot(context, packageName)) return@withLock false
        val hz = maxRefreshRate(context).toFloat().toString()
        val rates = Shell.putSystemSetting(ShellPolicy.MIN_REFRESH_RATE, hz) and
            Shell.putSystemSetting(ShellPolicy.PEAK_REFRESH_RATE, hz)
        val mode = Shell.setGameMode(ShellPolicy.MODE_PERFORMANCE, packageName)
        val cleaned = Shell.killCachedApps()
        if (!(rates && mode && cleaned)) Log.w(TAG, "Boost applied partly: rates=$rates mode=$mode cleanup=$cleaned")
        // The snapshot exists either way, so restore always runs for whatever did change.
        _active.value = true
        rates || mode
    }

    suspend fun restore(context: Context): Boolean = mutex.withLock { restoreLocked(context) }

    /** Restores a snapshot left behind by a process kill. True when there was one. */
    suspend fun recoverStale(context: Context): Boolean = mutex.withLock {
        val dirty = GameDeckPrefs.restoreRefresh(context) != null || GameDeckPrefs.restoreGamePackage(context) != null
        if (!RestoreRules.isStale(_active.value, dirty)) return@withLock false
        restoreLocked(context)
        true
    }

    private suspend fun snapshot(context: Context, packageName: String): Boolean {
        val min = Shell.getSystemSetting(ShellPolicy.MIN_REFRESH_RATE)
        val peak = Shell.getSystemSetting(ShellPolicy.PEAK_REFRESH_RATE)
        if (min == null || peak == null) {
            Log.w(TAG, "Could not read the refresh rate settings; Boost not applied")
            return false
        }
        val saved = GameDeckPrefs.saveRestoreRefresh(context, RefreshOriginal(min.value, peak.value)) &&
            GameDeckPrefs.saveRestoreGamePackage(context, packageName)
        if (!saved) Log.w(TAG, "Could not save the Boost snapshot; Boost not applied")
        return saved
    }

    /** True when nothing is left to restore. Each part is cleared only once it is back. */
    private suspend fun restoreLocked(context: Context): Boolean {
        val refresh = GameDeckPrefs.restoreRefresh(context)
        val gamePackage = GameDeckPrefs.restoreGamePackage(context)
        _active.value = false
        if (refresh == null && gamePackage == null) return true
        if (Shell.state.value != ShellState.Ready) {
            Log.w(TAG, "Shizuku is not ready; Boost settings will be restored once it is")
            return false
        }
        var clean = true
        if (refresh != null) {
            val min = restoreSetting(ShellPolicy.MIN_REFRESH_RATE, refresh.min)
            val peak = restoreSetting(ShellPolicy.PEAK_REFRESH_RATE, refresh.peak)
            if (min && peak) GameDeckPrefs.clearRestoreRefresh(context) else clean = false
        }
        if (gamePackage != null) {
            // An uninstalled game has no game mode left to reset.
            val reset = !isInstalled(context, gamePackage) ||
                Shell.setGameMode(ShellPolicy.MODE_STANDARD, gamePackage)
            if (reset) GameDeckPrefs.clearRestoreGamePackage(context) else clean = false
        }
        if (!clean) Log.w(TAG, "Some Boost settings could not be restored; will retry")
        return clean
    }

    private suspend fun restoreSetting(key: String, original: String?): Boolean =
        when (val plan = RestoreRules.planSetting(original)) {
            is SettingRestore.Put -> Shell.putSystemSetting(key, plan.value)
            SettingRestore.Delete -> Shell.deleteSystemSetting(key)
        }

    private fun isInstalled(context: Context, packageName: String): Boolean =
        try {
            context.packageManager.getApplicationInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    fun maxRefreshRate(context: Context): Int =
        context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.supportedModes
            ?.maxOfOrNull { it.refreshRate }
            ?.roundToInt()
            ?.coerceIn(ShellPolicy.MIN_RATE_HZ.toInt(), ShellPolicy.MAX_RATE_HZ.toInt())
            ?: 60
}
