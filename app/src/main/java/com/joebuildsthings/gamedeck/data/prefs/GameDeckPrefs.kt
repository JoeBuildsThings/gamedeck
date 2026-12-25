package com.joebuildsthings.gamedeck.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.joebuildsthings.gamedeck.core.recovery.RefreshOriginal

object GameDeckPrefs {

    private const val PREFS_NAME = "gamedeck_prefs"
    private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
    private const val KEY_AUTO_DETECT = "auto_detect"
    private const val KEY_AUTO_DETECT_USER_OFF = "auto_detect_user_off"
    private const val KEY_ADDED = "library_added"
    private const val KEY_HIDDEN = "library_hidden"
    private const val KEY_HANDLE_Y = "handle_y"
    private const val KEY_HANDLE_LEFT = "handle_left"
    private const val KEY_PROFILE_PREFIX = "profile_"
    private const val KEY_TUNE_PREFIX = "tune_"
    private const val KEY_LAST_EXIT_SEEN = "last_exit_seen"
    private const val KEY_LAST_GAME = "last_game"
    private const val KEY_LAST_SUMMARY = "last_summary"

    // Restore snapshot: the user's original values, written before a tool changes them.
    private const val KEY_RESTORE_DND = "restore_dnd"
    private const val KEY_RESTORE_BRIGHTNESS = "restore_brightness"
    private const val KEY_RESTORE_REFRESH = "restore_refresh"
    private const val KEY_RESTORE_MIN_RATE = "restore_min_rate"
    private const val KEY_RESTORE_PEAK_RATE = "restore_peak_rate"
    private const val KEY_RESTORE_GAME_PACKAGE = "restore_game_package"

    const val DEFAULT_HANDLE_Y = 240

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun wasNotificationPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ASKED, false)

    fun markNotificationPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
    }

    fun isAutoDetect(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_DETECT, false)

    fun setAutoDetect(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_DETECT, enabled).apply()
    }

    /** True only when the user switched detection off themselves; otherwise it turns on by itself. */
    fun isAutoDetectUserOff(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_DETECT_USER_OFF, false)

    fun setAutoDetectUserOff(context: Context, off: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_DETECT_USER_OFF, off).apply()
    }

    /** Apps the user added by hand. */
    fun addedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_ADDED, emptySet())?.toSet() ?: emptySet()

    /** Detected games the user removed from the lobby. */
    fun hiddenPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_HIDDEN, emptySet())?.toSet() ?: emptySet()

    fun saveLibrary(context: Context, added: Set<String>, hidden: Set<String>) {
        prefs(context).edit()
            .putStringSet(KEY_ADDED, added)
            .putStringSet(KEY_HIDDEN, hidden)
            .apply()
    }

    fun handleY(context: Context): Int = prefs(context).getInt(KEY_HANDLE_Y, DEFAULT_HANDLE_Y)

    fun saveHandleY(context: Context, y: Int) {
        prefs(context).edit().putInt(KEY_HANDLE_Y, y).apply()
    }

    fun isHandleLeft(context: Context): Boolean = prefs(context).getBoolean(KEY_HANDLE_LEFT, false)

    fun setHandleLeft(context: Context, left: Boolean) {
        prefs(context).edit().putBoolean(KEY_HANDLE_LEFT, left).apply()
    }

    fun gameProfile(context: Context, packageName: String): String? =
        prefs(context).getString(KEY_PROFILE_PREFIX + packageName, null)

    fun saveGameProfile(context: Context, packageName: String, encoded: String) {
        prefs(context).edit().putString(KEY_PROFILE_PREFIX + packageName, encoded).apply()
    }

    /** The resolution and frame cap the player last applied to a game, as GameTune stores it. */
    fun gameTune(context: Context, packageName: String): String? =
        prefs(context).getString(KEY_TUNE_PREFIX + packageName, null)

    fun saveGameTune(context: Context, packageName: String, encoded: String) {
        prefs(context).edit().putString(KEY_TUNE_PREFIX + packageName, encoded).apply()
    }

    /** Time of the newest process exit already shown in the logs. */
    fun lastExitSeen(context: Context): Long = prefs(context).getLong(KEY_LAST_EXIT_SEEN, 0L)

    fun saveLastExitSeen(context: Context, timeMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_EXIT_SEEN, timeMs).apply()
    }

    fun lastGame(context: Context): String? = prefs(context).getString(KEY_LAST_GAME, null)

    fun lastSummary(context: Context): String? = prefs(context).getString(KEY_LAST_SUMMARY, null)

    fun saveLastGame(context: Context, packageName: String, summary: String?) {
        prefs(context).edit().putString(KEY_LAST_GAME, packageName).putString(KEY_LAST_SUMMARY, summary).apply()
    }

    // region restore snapshot
    // Written with commit(), not apply(): the original must be on disk before the system
    // setting changes, or a process kill in between would lose it. Each writer returns false
    // when the write failed, and callers then leave the system setting alone.

    fun restoreDnd(context: Context): Int? = prefs(context).intOrNull(KEY_RESTORE_DND)

    fun saveRestoreDnd(context: Context, filter: Int): Boolean =
        prefs(context).edit().putInt(KEY_RESTORE_DND, filter).commit()

    fun clearRestoreDnd(context: Context): Boolean = prefs(context).edit().remove(KEY_RESTORE_DND).commit()

    fun restoreBrightness(context: Context): Int? = prefs(context).intOrNull(KEY_RESTORE_BRIGHTNESS)

    fun saveRestoreBrightness(context: Context, mode: Int): Boolean =
        prefs(context).edit().putInt(KEY_RESTORE_BRIGHTNESS, mode).commit()

    fun clearRestoreBrightness(context: Context): Boolean =
        prefs(context).edit().remove(KEY_RESTORE_BRIGHTNESS).commit()

    fun restoreRefresh(context: Context): RefreshOriginal? {
        val p = prefs(context)
        if (!p.getBoolean(KEY_RESTORE_REFRESH, false)) return null
        return RefreshOriginal(p.getString(KEY_RESTORE_MIN_RATE, null), p.getString(KEY_RESTORE_PEAK_RATE, null))
    }

    fun saveRestoreRefresh(context: Context, original: RefreshOriginal): Boolean =
        prefs(context).edit()
            .putBoolean(KEY_RESTORE_REFRESH, true)
            .putString(KEY_RESTORE_MIN_RATE, original.min)
            .putString(KEY_RESTORE_PEAK_RATE, original.peak)
            .commit()

    fun clearRestoreRefresh(context: Context): Boolean =
        prefs(context).edit()
            .remove(KEY_RESTORE_REFRESH)
            .remove(KEY_RESTORE_MIN_RATE)
            .remove(KEY_RESTORE_PEAK_RATE)
            .commit()

    fun restoreGamePackage(context: Context): String? = prefs(context).getString(KEY_RESTORE_GAME_PACKAGE, null)

    fun saveRestoreGamePackage(context: Context, packageName: String): Boolean =
        prefs(context).edit().putString(KEY_RESTORE_GAME_PACKAGE, packageName).commit()

    fun clearRestoreGamePackage(context: Context): Boolean =
        prefs(context).edit().remove(KEY_RESTORE_GAME_PACKAGE).commit()

    private fun SharedPreferences.intOrNull(key: String): Int? = if (contains(key)) getInt(key, 0) else null

    // endregion
}
