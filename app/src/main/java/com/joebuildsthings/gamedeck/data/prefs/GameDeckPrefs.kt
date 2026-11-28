package com.joebuildsthings.gamedeck.data.prefs

import android.content.Context

object GameDeckPrefs {

    private const val PREFS_NAME = "gamedeck_prefs"
    private const val KEY_OVERLAY_X = "overlay_x"
    private const val KEY_OVERLAY_Y = "overlay_y"
    private const val KEY_DRAG_LOCKED = "drag_locked"
    private const val KEY_PROFILE = "perf_profile"
    private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"

    const val DEFAULT_OVERLAY_X = 0
    const val DEFAULT_OVERLAY_Y = 220

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadOverlayX(context: Context): Int =
        prefs(context).getInt(KEY_OVERLAY_X, DEFAULT_OVERLAY_X)

    fun loadOverlayY(context: Context): Int =
        prefs(context).getInt(KEY_OVERLAY_Y, DEFAULT_OVERLAY_Y)

    fun saveOverlayPosition(context: Context, x: Int, y: Int) {
        prefs(context).edit()
            .putInt(KEY_OVERLAY_X, x)
            .putInt(KEY_OVERLAY_Y, y)
            .apply()
    }

    fun isDragLocked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DRAG_LOCKED, false)

    fun setDragLocked(context: Context, locked: Boolean) {
        prefs(context).edit().putBoolean(KEY_DRAG_LOCKED, locked).apply()
    }

    fun loadProfileName(context: Context): String? =
        prefs(context).getString(KEY_PROFILE, null)

    fun saveProfileName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_PROFILE, name).apply()
    }

    /** Notification permission is asked once, the first time the overlay starts. */
    fun wasNotificationPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ASKED, false)

    fun markNotificationPermissionAsked(context: Context) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
    }
}
