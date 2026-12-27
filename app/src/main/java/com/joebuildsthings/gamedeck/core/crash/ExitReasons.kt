package com.joebuildsthings.gamedeck.core.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.util.Log
import com.joebuildsthings.gamedeck.CrashLog
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/** Which exits deserve an entry in the logs, in plain words. Pure, unit tested. */
object ExitRules {
    private val UPDATE = Regex("installPackage|deletePackage|replace|update", RegexOption.IGNORE_CASE)

    /**
     * Null for exits nobody has to know about: a lobby dropped while it was not visible, an app
     * update, a clean stop, and crashes, which already have a full report of their own.
     */
    fun explain(reason: Int, isOverlay: Boolean, wasInUse: Boolean, description: String? = null): String? {
        // Before Android 14 an update looks like a force stop and only its description tells.
        if (description != null && UPDATE.containsMatchIn(description)) return null
        // The lobby may go at any time once it is off screen; that is how Android works.
        if (!isOverlay && !wasInUse) return null
        return when (reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> "the phone ran out of memory"
            ApplicationExitInfo.REASON_SIGNALED -> "it was killed, usually to free memory or by the phone's own cleaner"
            ApplicationExitInfo.REASON_ANR -> "it stopped answering"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "it crashed in native code"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "it used too much of the phone"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "it could not start in time"
            ApplicationExitInfo.REASON_OTHER -> "the system closed it, often a battery saver or a cleaner"
            ApplicationExitInfo.REASON_USER_REQUESTED ->
                if (isOverlay) "it was force stopped or swept away from Recents" else null
            else -> null
        }
    }
}

/** Turns Android's own record of why GameDeck was closed into log entries. */
object ExitReasons {
    private const val MAX = 16
    private const val TRACE_CHARS = 4_000

    /** Reads files and Binder data, so call it off the main thread. */
    fun collect(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return
        val seen = GameDeckPrefs.lastExitSeen(context)
        val exits = try {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX)
        } catch (e: RuntimeException) {
            Log.w("GameDeckExits", "Android gave no exit history", e)
            return
        }
        val fresh = exits.filter { it.timestamp > seen }
        // The first run only marks the spot: older exits belong to versions already replaced.
        if (seen > 0L) fresh.sortedBy { it.timestamp }.forEach { report(context, it) }
        val newest = exits.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()
        if (newest > seen) GameDeckPrefs.saveLastExitSeen(context, newest)
    }

    private fun report(context: Context, exit: ApplicationExitInfo) {
        val isOverlay = exit.processName.endsWith(":overlay")
        val inUse = exit.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE
        val why = ExitRules.explain(exit.reason, isOverlay, inUse, exit.description) ?: return
        val part = if (isOverlay) "in game overlay" else "lobby"
        val trace = if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            runCatching { exit.traceInputStream?.bufferedReader()?.use { it.readText().take(TRACE_CHARS) } }.getOrNull()
        } else {
            null
        }
        CrashLog.recordNote(
            context,
            exit.timestamp,
            "${CrashLog.CLOSED_BY_ANDROID} [$part]",
            buildString {
                appendLine("Android closed the $part: $why")
                appendLine("Reason ${exit.reason}, status ${exit.status}, memory ${exit.pss / 1024} MB")
                exit.description?.let { appendLine("Android says: $it") }
                trace?.let { append("\n").append(it) }
            }
        )
    }
}
