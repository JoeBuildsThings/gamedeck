package com.joebuildsthings.gamedeck.core.perf

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.joebuildsthings.gamedeck.core.recovery.RestoreRules
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/**
 * Turns adaptive brightness off while playing so the screen does not dim mid game.
 * Needs "Modify system settings". The user's mode is saved to storage before it changes and
 * put back when the game closes, even if the process was killed in between.
 */
object BrightnessLock {
    private const val TAG = "GameDeckBrightness"

    /** True while this process holds the setting. Only the overlay process ever does. */
    @Volatile
    var active: Boolean = false
        private set

    fun canWrite(context: Context): Boolean = Settings.System.canWrite(context)

    fun lock(context: Context): Boolean {
        if (!canWrite(context)) return false
        val resolver = context.contentResolver
        if (GameDeckPrefs.restoreBrightness(context) == null) {
            val current = Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            if (!GameDeckPrefs.saveRestoreBrightness(context, current)) {
                Log.w(TAG, "Could not save the brightness snapshot; leaving it unchanged")
                return false
            }
        }
        return write(context, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL).also { active = it }
    }

    fun unlock(context: Context) {
        active = false
        val saved = GameDeckPrefs.restoreBrightness(context) ?: return
        if (write(context, saved)) GameDeckPrefs.clearRestoreBrightness(context)
    }

    /** Puts back a brightness mode left behind by a process kill. */
    fun recoverStale(context: Context) {
        if (RestoreRules.isStale(active, GameDeckPrefs.restoreBrightness(context) != null)) unlock(context)
    }

    private fun write(context: Context, mode: Int): Boolean {
        if (!canWrite(context)) {
            Log.w(TAG, "Modify system settings is off; will retry on next start")
            return false
        }
        return try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode) &&
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, -1) == mode
        } catch (e: SecurityException) {
            Log.w(TAG, "Writing the brightness mode failed", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Writing the brightness mode failed", e)
            false
        }
    }
}
