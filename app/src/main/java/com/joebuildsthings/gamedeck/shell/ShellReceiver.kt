package com.joebuildsthings.gamedeck.shell

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.core.tune.GameTune
import com.joebuildsthings.gamedeck.core.tune.TuneResult
import com.joebuildsthings.gamedeck.core.tune.Tuner
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The overlay's way to Shizuku. The overlay never loads the library itself, which keeps it small;
 * it sends a request here, the lobby process wakes for a moment, does the work and answers.
 * Not exported, so only GameDeck can send to it.
 */
class ShellReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    ACTION_BOOST -> boost(app, intent.getLongExtra(EXTRA_DELAY, 0L))
                    ACTION_BOOST_END -> endBoost(app)
                    ACTION_TUNE -> tune(app, intent)
                }
            } catch (e: Exception) {
                CrashLog.record(app, "ShellReceiver", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun boost(context: Context, delayMs: Long) {
        if (!Shell.awaitReady(WAIT_MS)) return answer(context, ACTION_BOOST) { putExtra(EXTRA_OK, false) }
        // A game that was just opened must be in front first, so Android counts it as in use.
        delay(delayMs.coerceIn(0L, MAX_DELAY_MS))
        val before = freeMemory(context)
        val closed = Shell.closeSpareApps()
        val cpuHeld = Shell.isRoot && holdCpu(context)
        delay(SETTLE_MS)
        val freed = ((freeMemory(context) - before) / MB).toInt().coerceAtLeast(0)
        answer(context, ACTION_BOOST) {
            putExtra(EXTRA_OK, closed)
            putExtra(EXTRA_FREED_MB, freed)
            putExtra(EXTRA_CPU_HELD, cpuHeld)
        }
    }

    /** The first snapshot is the player's own; one taken while boosted would restore the boost. */
    private suspend fun holdCpu(context: Context): Boolean {
        val saved = GameDeckPrefs.restoreCpu(context) != null
        val before = Shell.holdCpuAtTop() ?: return saved
        if (saved || GameDeckPrefs.saveRestoreCpu(context, before)) return true
        Shell.restoreCpu(before)
        return false
    }

    private suspend fun endBoost(context: Context) {
        val old = GameDeckPrefs.restoreCpu(context) ?: return
        if (!Shell.awaitReady(WAIT_MS)) return
        // A phone that is still busy closing the game may need a second try. The snapshot stays until one works.
        repeat(2) {
            if (Shell.restoreCpu(old)) {
                GameDeckPrefs.clearRestoreCpu(context)
                return
            }
        }
    }

    private suspend fun tune(context: Context, intent: Intent) {
        val target = intent.getStringExtra(EXTRA_PACKAGE) ?: return
        val wanted = GameTune.decode(intent.getStringExtra(EXTRA_TUNE))
        val result = if (Shell.awaitReady(WAIT_MS)) Tuner.apply(context, target, wanted) else TuneResult.NeedsShizuku
        answer(context, ACTION_TUNE) {
            putExtra(EXTRA_PACKAGE, target)
            putExtra(EXTRA_RESULT, result.name)
        }
    }

    private fun freeMemory(context: Context): Long = ActivityManager.MemoryInfo().also {
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
    }.availMem

    private inline fun answer(context: Context, action: String, extras: Intent.() -> Unit) {
        context.sendBroadcast(Intent(ACTION_ANSWER).setPackage(context.packageName).putExtra(EXTRA_ACTION, action).apply(extras))
    }

    companion object {
        const val ACTION_BOOST = "com.joebuildsthings.gamedeck.BOOST"
        const val ACTION_BOOST_END = "com.joebuildsthings.gamedeck.BOOST_END"
        const val ACTION_TUNE = "com.joebuildsthings.gamedeck.TUNE"

        /** Private broadcast back to the overlay, with the request in [EXTRA_ACTION]. */
        const val ACTION_ANSWER = "com.joebuildsthings.gamedeck.SHELL_ANSWER"
        const val EXTRA_ACTION = "action"
        const val EXTRA_OK = "ok"
        const val EXTRA_FREED_MB = "freed_mb"
        const val EXTRA_CPU_HELD = "cpu_held"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_TUNE = "tune"
        const val EXTRA_RESULT = "result"
        const val EXTRA_DELAY = "delay"

        private const val WAIT_MS = 4_000L
        private const val MAX_DELAY_MS = 5_000L
        private const val SETTLE_MS = 700L
        private const val MB = 1024 * 1024

        fun send(context: Context, action: String, extras: Intent.() -> Unit = {}) {
            try {
                context.sendBroadcast(Intent(context, ShellReceiver::class.java).setAction(action).apply(extras))
            } catch (e: RuntimeException) {
                Log.w("GameDeckShell", "$action was not sent", e)
            }
        }
    }
}
