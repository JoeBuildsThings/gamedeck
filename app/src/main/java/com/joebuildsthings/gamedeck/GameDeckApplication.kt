package com.joebuildsthings.gamedeck

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.ui.components.Bay
import com.joebuildsthings.gamedeck.core.recovery.Recovery
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.shell.ShellStatus
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * One class, two processes. The overlay process sets up nothing but the crash log and its link to
 * Shizuku: it must stay small beside a game.
 */
class GameDeckApplication : Application() {

    /** Work that outlives any one screen. Lobby process only. */
    private val appScope by lazy {
        CoroutineScope(
            SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, err ->
                CrashLog.record(this, "GameDeckApplication.appScope", err)
            }
        )
    }

    private val isLobby: Boolean get() = getProcessName() == packageName

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Shell.shareBetweenProcesses(isOverlay = !isLobby)
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        if (!isLobby) return
        try {
            ShellStatus.init(this)
        } catch (e: RuntimeException) {
            CrashLog.record(this, "ShellStatus.init", e)
        }
        appScope.launch {
            ShellStatus.state.filter { it == ShellState.Ready }.collect { Recovery.restoreOldBoost(this@GameDeckApplication) }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // No GameDeck screen is visible: drop decoded icons until the lobby comes back.
        if (isLobby && level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            GameLibrary.trimMemory()
            Bay.release()
        }
    }
}
