package com.joebuildsthings.gamedeck.data.prefs

import android.content.Context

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
    private const val KEY_LAST_GAME = "last_game"
    private const val KEY_LAST_SUMMARY = "last_summary"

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

    fun lastGame(context: Context): String? = prefs(context).getString(KEY_LAST_GAME, null)

    fun lastSummary(context: Context): String? = prefs(context).getString(KEY_LAST_SUMMARY, null)

    fun saveLastGame(context: Context, packageName: String, summary: String?) {
        prefs(context).edit().putString(KEY_LAST_GAME, packageName).putString(KEY_LAST_SUMMARY, summary).apply()
    }
}
