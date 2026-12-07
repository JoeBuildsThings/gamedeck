package com.joebuildsthings.gamedeck

import android.app.Application
import android.util.Log
import com.joebuildsthings.gamedeck.core.recovery.Recovery
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.shell.Shell
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class GameDeckApplication : Application() {

    /** Process wide work that outlives any one screen or service, such as recovery. */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, err ->
            Log.e("GameDeck", "Background task failed", err)
            CrashLog.record(this, "GameDeckApplication.appScope", err)
        }
    )

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        GameDeckState.init(this)
        try {
            Shell.init(this)
        } catch (e: RuntimeException) {
            CrashLog.record(this, "Shell.init", e)
        }
        // A new process means no game tools are in use: anything still changed was left by a kill.
        Recovery.start(this, appScope)
    }
}
