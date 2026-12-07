package com.joebuildsthings.gamedeck.core.recovery

import android.content.Context
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.perf.Boost
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Puts back system settings a killed process left changed. Do Not Disturb and brightness are
 * restored at once; refresh rate and game mode need Shizuku, so they wait until it is ready.
 */
object Recovery {

    /** Safe at any time: a tool that is in use in this process is never touched. */
    fun restoreLocalSettings(context: Context) {
        FocusMode.recoverStale(context)
        BrightnessLock.recoverStale(context)
    }

    fun start(context: Context, scope: CoroutineScope) {
        val app = context.applicationContext
        restoreLocalSettings(app)
        scope.launch {
            Shell.state.filter { it == ShellState.Ready }.collect {
                val recovered = Boost.recoverStale(app)
                // Recovery started the privileged process only for itself; stop it again.
                if (recovered && !GameDeckState.serviceRunning.value) Shell.unbind()
            }
        }
    }
}
