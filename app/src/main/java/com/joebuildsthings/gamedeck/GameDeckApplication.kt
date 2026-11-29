package com.joebuildsthings.gamedeck

import android.app.Application
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.shell.Shell

class GameDeckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        GameDeckState.init(this)
        runCatching { Shell.init(this) }.onFailure { CrashLog.record(this, "Shell.init", it) }
    }
}
