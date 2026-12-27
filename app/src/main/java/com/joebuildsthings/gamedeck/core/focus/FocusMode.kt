package com.joebuildsthings.gamedeck.core.focus

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.joebuildsthings.gamedeck.core.recovery.RestoreRules
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/**
 * Do Not Disturb while playing. Needs notification policy access, which the user grants in
 * Settings. The user's filter is saved to storage before it changes and put back when the
 * game closes, even if the process was killed in between.
 */
object FocusMode {
    private const val TAG = "GameDeckFocus"
    private const val CHECKS = 40
    private const val CHECK_MS = 50L

    /** True while this process holds the setting. Only the overlay process ever does. */
    @Volatile
    var active: Boolean = false
        private set

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun enable(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        // Keep an older snapshot: it holds the user's real filter, not one GameDeck set.
        if (GameDeckPrefs.restoreDnd(context) == null && !GameDeckPrefs.saveRestoreDnd(context, nm.currentInterruptionFilter)) {
            Log.w(TAG, "Could not save the Do Not Disturb snapshot; leaving it unchanged")
            return false
        }
        return try {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            active = true
            isOn(nm).also { if (!it) disable(context) }
        } catch (e: SecurityException) {
            Log.w(TAG, "Do Not Disturb access was revoked", e)
            false
        }
    }

    fun disable(context: Context) {
        active = false
        val saved = GameDeckPrefs.restoreDnd(context) ?: return
        if (restore(context, saved)) GameDeckPrefs.clearRestoreDnd(context)
    }

    /** Puts back a filter left behind by a process kill. */
    fun recoverStale(context: Context) {
        if (RestoreRules.isStale(active, GameDeckPrefs.restoreDnd(context) != null)) disable(context)
    }

    /** Android applies the change on its own thread, so it is given a moment. Worker thread only. */
    private fun isOn(nm: NotificationManager): Boolean {
        repeat(CHECKS) {
            if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return true
            SystemClock.sleep(CHECK_MS)
        }
        Log.w(TAG, "Android accepted Do Not Disturb but did not turn it on")
        return false
    }

    private fun restore(context: Context, filter: Int): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.isNotificationPolicyAccessGranted) {
            Log.w(TAG, "Cannot restore Do Not Disturb without access; will retry on next start")
            return false
        }
        val target = if (filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            filter
        }
        return try {
            nm.setInterruptionFilter(target)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Restoring Do Not Disturb failed", e)
            false
        }
    }
}
