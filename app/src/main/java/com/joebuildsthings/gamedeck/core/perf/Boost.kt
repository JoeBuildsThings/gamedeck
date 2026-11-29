package com.joebuildsthings.gamedeck.core.perf

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/** Shell commands for Boost. Pure, unit tested. */
object BoostCommands {
    fun apply(packageName: String, hz: Int): List<String> = listOf(
        // Lift the refresh rate floor and ceiling so the OEM cannot drop the game to 60 Hz.
        "settings put system min_refresh_rate $hz.0",
        "settings put system peak_refresh_rate $hz.0",
        // Android 12+ game mode; honoured by games and OEMs that support it.
        "cmd game mode performance $packageName",
        // Free memory held by cached background apps.
        "am kill-all"
    )

    fun restore(packageName: String, minRate: String?, peakRate: String?): List<String> = listOf(
        restoreSetting("min_refresh_rate", minRate),
        restoreSetting("peak_refresh_rate", peakRate),
        "cmd game mode standard $packageName"
    )

    fun restoreSetting(key: String, value: String?): String =
        if (value.isNullOrBlank() || value == "null") "settings delete system $key" else "settings put system $key $value"
}

/**
 * Real performance changes, through Shizuku: maximum refresh rate, performance game mode and
 * background cleanup. Every change is recorded and undone when the game closes. Results depend
 * on the phone; a normal app cannot change CPU or GPU clocks at all.
 */
object Boost {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var saved: Pair<String?, String?>? = null
    private var boostedPackage: String? = null

    suspend fun apply(context: Context, packageName: String): Boolean {
        if (Shell.state.value != ShellState.Ready) return false
        if (saved == null) {
            saved = Shell.run("settings get system min_refresh_rate")?.trim() to
                Shell.run("settings get system peak_refresh_rate")?.trim()
        }
        BoostCommands.apply(packageName, maxRefreshRate(context)).forEach { Shell.run(it) }
        boostedPackage = packageName
        _active.value = true
        return true
    }

    suspend fun restore() {
        val pkg = boostedPackage ?: return
        val (minRate, peakRate) = saved ?: (null to null)
        BoostCommands.restore(pkg, minRate, peakRate).forEach { Shell.run(it) }
        saved = null
        boostedPackage = null
        _active.value = false
    }

    fun maxRefreshRate(context: Context): Int =
        context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.supportedModes
            ?.maxOfOrNull { it.refreshRate }
            ?.roundToInt()
            ?: 60
}
