package com.joebuildsthings.gamedeck

import android.app.Application
import com.joebuildsthings.gamedeck.core.state.GameDeckState

class GameDeckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        GameDeckState.init(this)
    }
}
