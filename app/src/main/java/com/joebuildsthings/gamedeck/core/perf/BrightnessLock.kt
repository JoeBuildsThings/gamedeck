package com.joebuildsthings.gamedeck.core.perf

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Turns adaptive brightness off while playing so the screen does not dim mid game.
 * Needs "Modify system settings"; the previous mode is restored when the game closes.
 */
object BrightnessLock {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var savedMode: Int? = null

    fun canWrite(context: Context): Boolean = Settings.System.canWrite(context)

    fun lock(context: Context): Boolean {
        if (!canWrite(context)) return false
        val resolver = context.contentResolver
        return runCatching {
            if (savedMode == null) {
                savedMode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            }
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            _active.value = true
            true
        }.getOrDefault(false)
    }

    fun unlock(context: Context) {
        val mode = savedMode
        if (mode != null && canWrite(context)) {
            runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode) }
        }
        savedMode = null
        _active.value = false
    }
}
