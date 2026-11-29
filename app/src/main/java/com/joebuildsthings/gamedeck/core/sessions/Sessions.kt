package com.joebuildsthings.gamedeck.core.sessions

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One finished play session. */
data class SessionRecord(
    val packageName: String,
    val label: String,
    val startMs: Long,
    val endMs: Long,
    val avgTempC: Float,
    val peakTempC: Float,
    val throttledMs: Long,
    val batteryStart: Int,
    val batteryEnd: Int,
    val avgFps: Float?,
    val lowFps: Float?,
    /** Battery temperature every 15 seconds, for the chart. */
    val temps: List<Float>
) {
    val durationMs: Long get() = endMs - startMs

    /** Battery percent used per hour; null for sessions under a minute. */
    val drainPerHour: Float?
        get() = if (durationMs < 60_000) null else (batteryStart - batteryEnd).coerceAtLeast(0) * 3_600_000f / durationMs
}

/**
 * Accumulates samples while a game is open. Pure (no Android calls), unit tested.
 * The service feeds it once per sampling tick and calls [finish] when the game closes.
 */
class SessionRecorder(
    private val packageName: String,
    private val label: String,
    private val startMs: Long
) {
    private var tempSum = 0.0
    private var tempCount = 0
    private var peak = 0f
    private var throttledMs = 0L
    private var lastMs = startMs
    private var batteryStart: Int? = null
    private var batteryEnd = 0
    private var fpsSum = 0.0
    private var fpsCount = 0
    private var lowest: Float? = null
    private val temps = mutableListOf<Float>()
    private var nextTempAt = startMs

    fun add(nowMs: Long, tempC: Float, battery: Int, throttling: Boolean, fps: Float?, lowFps: Float?) {
        val elapsed = (nowMs - lastMs).coerceIn(0L, 10_000L)
        lastMs = nowMs
        if (tempC > 0f) {
            tempSum += tempC
            tempCount++
            if (tempC > peak) peak = tempC
            if (nowMs >= nextTempAt && temps.size < MAX_POINTS) {
                temps += tempC
                nextTempAt = nowMs + TEMP_STEP_MS
            }
        }
        if (throttling) throttledMs += elapsed
        if (batteryStart == null) batteryStart = battery
        batteryEnd = battery
        if (fps != null && fps > 0f) {
            fpsSum += fps
            fpsCount++
        }
        if (lowFps != null && lowFps > 0f) lowest = minOf(lowest ?: lowFps, lowFps)
    }

    /** Null when the session was too short to be worth keeping. */
    fun finish(endMs: Long): SessionRecord? {
        if (endMs - startMs < MIN_SESSION_MS || tempCount == 0) return null
        return SessionRecord(
            packageName = packageName,
            label = label,
            startMs = startMs,
            endMs = endMs,
            avgTempC = (tempSum / tempCount).toFloat(),
            peakTempC = peak,
            throttledMs = throttledMs,
            batteryStart = batteryStart ?: batteryEnd,
            batteryEnd = batteryEnd,
            avgFps = if (fpsCount > 0) (fpsSum / fpsCount).toFloat() else null,
            lowFps = lowest,
            temps = temps.toList()
        )
    }

    companion object {
        const val MIN_SESSION_MS = 30_000L
        const val TEMP_STEP_MS = 15_000L
        const val MAX_POINTS = 480
    }
}

/** Sessions stored as JSON lines in private storage. Nothing leaves the device. */
object SessionStore {
    private const val FILE = "sessions.jsonl"
    private const val KEEP = 300

    suspend fun append(context: Context, record: SessionRecord) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, FILE)
            val lines = if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()
            val next = (lines + toJson(record).toString()).takeLast(KEEP)
            file.writeText(next.joinToString("\n") + "\n")
        }
    }

    /** Newest first. */
    suspend fun all(context: Context): List<SessionRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, FILE)
            if (!file.exists()) emptyList() else file.readLines().mapNotNull { fromJson(it) }.reversed()
        }.getOrDefault(emptyList())
    }

    private fun toJson(r: SessionRecord): JSONObject = JSONObject().apply {
        put("pkg", r.packageName)
        put("label", r.label)
        put("start", r.startMs)
        put("end", r.endMs)
        put("avgT", r.avgTempC.toDouble())
        put("peakT", r.peakTempC.toDouble())
        put("thr", r.throttledMs)
        put("b0", r.batteryStart)
        put("b1", r.batteryEnd)
        r.avgFps?.let { put("fps", it.toDouble()) }
        r.lowFps?.let { put("low", it.toDouble()) }
        put("temps", JSONArray(r.temps.map { it.toDouble() }))
    }

    private fun fromJson(line: String): SessionRecord? = runCatching {
        val o = JSONObject(line)
        val arr = o.optJSONArray("temps") ?: JSONArray()
        SessionRecord(
            packageName = o.getString("pkg"),
            label = o.optString("label", o.getString("pkg")),
            startMs = o.getLong("start"),
            endMs = o.getLong("end"),
            avgTempC = o.getDouble("avgT").toFloat(),
            peakTempC = o.getDouble("peakT").toFloat(),
            throttledMs = o.optLong("thr", 0L),
            batteryStart = o.optInt("b0", 0),
            batteryEnd = o.optInt("b1", 0),
            avgFps = if (o.has("fps")) o.getDouble("fps").toFloat() else null,
            lowFps = if (o.has("low")) o.getDouble("low").toFloat() else null,
            temps = List(arr.length()) { arr.getDouble(it).toFloat() }
        )
    }.getOrNull()
}

/** Short summaries shared by the lobby and the widget. Pure, unit tested. */
object SessionFormat {
    fun summary(r: SessionRecord): String {
        val minutes = (r.durationMs / 60_000).coerceAtLeast(1)
        val time = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
        val drain = r.drainPerHour?.let { " · ${it.toInt()}%/h" } ?: ""
        return "$time · peak ${"%.1f".format(r.peakTempC)}°C$drain"
    }
}
