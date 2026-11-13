package com.joebuildsthings.gamedeck

import android.app.Application

class GameDeckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
