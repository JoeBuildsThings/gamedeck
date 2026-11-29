package com.joebuildsthings.gamedeck.core.detect

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/**
 * Usage access is the only rootless, store safe way to know which app is in front.
 * Accessibility services would also work, but Android 13 and 15 lock them behind
 * restricted settings for apps installed outside a store.
 */
object UsageAccess {
    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }
}

/**
 * Tracks the foreground app by replaying ACTIVITY_RESUMED events since the last poll.
 * Each query overlaps the previous one slightly so late delivered events are not missed;
 * events arrive in order, so the last resume in the window is always the newest. Some OEM
 * builds report events late or not at all, so aggregated usage stats are a fallback.
 */
class ForegroundTracker(context: Context) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val event = UsageEvents.Event()
    private var lastQueryMs = System.currentTimeMillis() - BOOTSTRAP_MS
    private var current: String? = null

    fun poll(): String? {
        val manager = usm ?: return current
        val end = System.currentTimeMillis()
        val events = manager.queryEvents(lastQueryMs, end)
        var sawEvent = false
        if (events != null) {
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    current = event.packageName
                    sawEvent = true
                }
            }
        }
        if (!sawEvent && current == null) current = fallback(manager, end)
        lastQueryMs = end - OVERLAP_MS
        return current
    }

    private fun fallback(manager: UsageStatsManager, end: Long): String? = runCatching {
        manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - BOOTSTRAP_MS, end)
            .filter { it.lastTimeUsed > 0 }
            .maxByOrNull { it.lastTimeUsed }
            ?.packageName
    }.getOrNull()

    private companion object {
        const val BOOTSTRAP_MS = 60_000L
        const val OVERLAP_MS = 2_000L
    }
}

object PlayTime {
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    /** Foreground time per package over the last seven days. Empty without usage access. */
    fun lastWeek(context: Context, nowMs: Long = System.currentTimeMillis()): Map<String, Long> {
        if (!UsageAccess.isGranted(context)) return emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        return runCatching {
            usm.queryAndAggregateUsageStats(nowMs - WEEK_MS, nowMs)
                .mapValues { it.value.totalTimeInForeground }
        }.getOrDefault(emptyMap())
    }

    /** "2h 14m", "35m", "Under 1m". Pure, unit tested. */
    fun format(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes < 1 -> "Under 1m"
            minutes < 60 -> "${minutes}m"
            else -> "${minutes / 60}h ${minutes % 60}m"
        }
    }

    /** "04:07" or "1:02:09". Pure, unit tested. */
    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
