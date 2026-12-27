package com.joebuildsthings.gamedeck.core.perf

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.joebuildsthings.gamedeck.core.recovery.RestoreRules
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/**
 * Holds battery saver off while playing: it tells the chip to run slower, which a game feels at
 * once. Needs one grant through Shizuku. Battery saver comes back when the game closes.
 */
object BatterySaver {
    private const val TAG = "GameDeckSaver"
    private const val LOW_POWER = "low_power"
    private const val CHECKS = 20
    private const val CHECK_MS = 50L

    /** True while this process holds the setting. Only the overlay process ever does. */
    @Volatile
    private var active = false

    fun canChange(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** True when battery saver is off afterwards, whether or not it had been on. Worker thread only. */
    fun holdOff(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        if (!power.isPowerSaveMode) return true
        if (!canChange(context) || !GameDeckPrefs.saveRestoreBatterySaver(context)) return false
        active = true
        return write(context, 0) && settles(power, false)
    }

    fun release(context: Context) {
        active = false
        if (GameDeckPrefs.restoreBatterySaver(context) && canChange(context) && write(context, 1)) {
            GameDeckPrefs.clearRestoreBatterySaver(context)
        }
    }

    /** Puts battery saver back after a process kill. */
    fun recoverStale(context: Context) {
        if (RestoreRules.isStale(active, GameDeckPrefs.restoreBatterySaver(context))) release(context)
    }

    private fun settles(power: PowerManager, on: Boolean): Boolean {
        repeat(CHECKS) {
            if (power.isPowerSaveMode == on) return true
            SystemClock.sleep(CHECK_MS)
        }
        return power.isPowerSaveMode == on
    }

    private fun write(context: Context, value: Int): Boolean = try {
        Settings.Global.putInt(context.contentResolver, LOW_POWER, value)
    } catch (e: SecurityException) {
        Log.w(TAG, "Battery saver could not be changed", e)
        false
    }
}
