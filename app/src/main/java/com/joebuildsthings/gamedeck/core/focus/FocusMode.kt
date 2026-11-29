package com.joebuildsthings.gamedeck.core.focus

import android.app.NotificationManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Do Not Disturb while playing. Needs notification policy access, which the user grants in
 * Settings. The previous filter is restored when the game closes, so the user's own DND
 * schedule is never overwritten.
 */
object FocusMode {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var previousFilter: Int? = null

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun enable(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        if (previousFilter == null) previousFilter = nm.currentInterruptionFilter
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        _active.value = true
        return true
    }

    fun disable(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val restore = previousFilter
        if (nm != null && restore != null && nm.isNotificationPolicyAccessGranted) {
            runCatching { nm.setInterruptionFilter(restore) }
        }
        previousFilter = null
        _active.value = false
    }
}
