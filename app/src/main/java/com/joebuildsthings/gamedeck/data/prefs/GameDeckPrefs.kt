package com.joebuildsthings.gamedeck.data.prefs

import android.content.Context

object GameDeckPrefs {

    private const val PREFS_NAME = "gamedeck_prefs"
    private const val KEY_PROFILE = "perf_profile"
    private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
    private const val KEY_AUTO_DETECT = "auto_detect"
    private const val KEY_ADDED = "library_added"
    private const val KEY_HIDDEN = "library_hidden"
    private const val KEY_HANDLE_Y = "handle_y"
    private const val KEY_HANDLE_LEFT = "handle_left"

    const val DEFAULT_HANDLE_Y = 240

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProfileName(context: Context): String? = prefs(context).getString(KEY_PROFILE, null)

    fun saveProfileName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_PROFILE, name).apply()
    }

    fun wasNotificationPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ASKED, false)

    fun markNotificationPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
    }

    fun isAutoDetect(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_DETECT, false)

    fun setAutoDetect(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_DETECT, enabled).apply()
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
}
