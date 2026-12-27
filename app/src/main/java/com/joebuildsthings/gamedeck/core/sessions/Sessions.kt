package com.joebuildsthings.gamedeck.core.sessions

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
    val temps: List<Float>,
    /**
     * Share of the session with live FPS readings, 0 to 1. FPS is read only while the
     * sidebar is open, so averages over a small share would misrepresent the session.
     */
    val fpsCoverage: Float = 1f
) {
    val durationMs: Long get() = endMs - startMs

    /** Average FPS, only when enough of the session was measured to stand for it. */
    val reportedAvgFps: Float? get() = avgFps?.takeIf { fpsCoverage >= MIN_FPS_COVERAGE }

    companion object {
        const val MIN_FPS_COVERAGE = 0.25f
    }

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
    // Samples arrive every second with the panel open and every ten with it closed, so averages
    // are weighted by the time each sample stands for.
    private var tempSum = 0.0
    private var tempMs = 0L
    private var peak = 0f
    private var throttledMs = 0L
    private var lastMs = startMs
    private var batteryStart: Int? = null
    private var batteryEnd = 0
    private var fpsSum = 0.0
    private var fpsMs = 0L
    private var lowest: Float? = null
    private val temps = mutableListOf<Float>()
    private var nextTempAt = startMs

    fun add(nowMs: Long, tempC: Float, battery: Int, throttling: Boolean, fps: Float?, lowFps: Float?) {
        val elapsed = (nowMs - lastMs).coerceIn(1L, MAX_GAP_MS)
        lastMs = nowMs
        if (tempC > 0f) {
            tempSum += tempC.toDouble() * elapsed
            tempMs += elapsed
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
            fpsSum += fps.toDouble() * elapsed
            fpsMs += elapsed
        }
        if (lowFps != null && lowFps > 0f) lowest = minOf(lowest ?: lowFps, lowFps)
    }

    /** Null when the session was too short to be worth keeping. */
    fun finish(endMs: Long): SessionRecord? {
        if (endMs - startMs < MIN_SESSION_MS || tempMs == 0L) return null
        return SessionRecord(
            packageName = packageName,
            label = label,
            startMs = startMs,
            endMs = endMs,
            avgTempC = (tempSum / tempMs).toFloat(),
            peakTempC = peak,
            throttledMs = throttledMs,
            batteryStart = batteryStart ?: batteryEnd,
            batteryEnd = batteryEnd,
            avgFps = if (fpsMs > 0) (fpsSum / fpsMs).toFloat() else null,
            lowFps = lowest,
            temps = thin(temps, STORED_POINTS),
            fpsCoverage = (fpsMs.toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
        )
    }

    companion object {
        const val MIN_SESSION_MS = 30_000L
        const val TEMP_STEP_MS = 15_000L
        const val MAX_POINTS = 480
        const val STORED_POINTS = 60
        private const val MAX_GAP_MS = 30_000L

        /** At most [max] points: the peak of each evenly sized group, so a hot spell never vanishes. */
        fun thin(values: List<Float>, max: Int): List<Float> {
            if (values.size <= max) return values.toList()
            return List(max) { i ->
                values.subList(i * values.size / max, (i + 1) * values.size / max).max()
            }
        }
    }
}

/**
 * Sessions stored as JSON lines in private storage. Nothing leaves the device.
 * Only the overlay process writes and only the lobby reads. A save adds one line at the end; the
 * file is rewritten, through an atomic rename, only once it has grown well past [KEEP]. A line cut
 * short by a kill is skipped on read and never swallows the next one.
 */
object SessionStore {
    private const val TAG = "GameDeckSessions"
    private const val FILE = "sessions.jsonl"
    const val KEEP = 300

    private const val SLACK = 50
    private val lock = Any()

    /** Blocking, and free of coroutines, because the overlay calls it from its worker thread. */
    fun append(context: Context, record: SessionRecord): Boolean =
        try {
            append(context.filesDir, record)
            true
        } catch (e: IOException) {
            Log.e(TAG, "Saving the session failed", e)
            false
        }

    /** Newest first. */
    suspend fun all(context: Context): List<SessionRecord> =
        try {
            all(context.filesDir)
        } catch (e: IOException) {
            Log.e(TAG, "Reading sessions failed", e)
            emptyList()
        }

    /** The newest sessions of one game, parsing no others. Blocking: worker thread only. */
    fun recent(context: Context, packageName: String, count: Int): List<SessionRecord> =
        try {
            recent(context.filesDir, packageName, count)
        } catch (e: IOException) {
            Log.e(TAG, "Reading sessions failed", e)
            emptyList()
        }

    internal fun recent(dir: File, packageName: String, count: Int): List<SessionRecord> =
        readLines(File(dir, FILE)).asReversed().asSequence()
            .filter { PACKAGE.find(it)?.groupValues?.get(1) == packageName }
            .mapNotNull { fromJson(it) }.take(count).toList()

    /** The newest session of each game, without parsing the older ones. */
    suspend fun latest(context: Context): Map<String, SessionRecord> =
        try {
            withContext(Dispatchers.IO) { latest(context.filesDir) }
        } catch (e: IOException) {
            Log.e(TAG, "Reading sessions failed", e)
            emptyMap()
        }

    internal fun append(dir: File, record: SessionRecord) = synchronized(lock) {
        val file = File(dir, FILE)
        RandomAccessFile(file, "rw").use { out ->
            val size = out.length()
            var line = toJson(record).toString() + "\n"
            if (size > 0) {
                out.seek(size - 1)
                if (out.read() != '\n'.code) line = "\n" + line
            }
            out.seek(size)
            out.write(line.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        val lines = readLines(file)
        if (lines.size > KEEP + SLACK) {
            val kept = lines.filter { fromJson(it) != null }.takeLast(KEEP)
            writeAtomically(file, kept.joinToString(separator = "\n", postfix = "\n"))
        }
    }

    internal suspend fun all(dir: File): List<SessionRecord> = withContext(Dispatchers.IO) {
        readLines(File(dir, FILE)).mapNotNull { fromJson(it) }.reversed()
    }

    internal fun latest(dir: File): Map<String, SessionRecord> {
        val found = LinkedHashMap<String, SessionRecord>()
        for (line in readLines(File(dir, FILE)).asReversed()) {
            val pkg = PACKAGE.find(line)?.groupValues?.get(1) ?: continue
            if (pkg !in found) fromJson(line)?.let { found[pkg] = it }
        }
        return found
    }

    private val PACKAGE = Regex("\"pkg\":\"([^\"]+)\"")

    private fun readLines(file: File): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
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
        put("fpsCov", r.fpsCoverage.toDouble())
        put("temps", JSONArray(r.temps.map { it.toDouble() }))
    }

    /** Null for a line that is not a complete record, such as one cut short by a crash. */
    internal fun fromJson(line: String): SessionRecord? = try {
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
            temps = List(arr.length()) { arr.getDouble(it).toFloat() },
            // Records from before coverage was tracked were sampled the whole session.
            fpsCoverage = o.optDouble("fpsCov", 1.0).toFloat()
        )
    } catch (_: JSONException) {
        null
    }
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
