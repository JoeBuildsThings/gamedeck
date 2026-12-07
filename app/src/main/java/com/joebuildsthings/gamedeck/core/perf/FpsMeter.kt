package com.joebuildsthings.gamedeck.core.perf

import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState

data class FpsReading(val fps: Float, val lowFps: Float)

/** Pure parsing helpers, unit tested. */
object FpsMath {
    private const val PENDING = Long.MAX_VALUE
    private const val SECOND_NS = 1_000_000_000L
    private val WHITESPACE = Regex("\\s+")

    /**
     * Picks the game's render layer from `dumpsys SurfaceFlinger --list`. Games draw into a
     * SurfaceView, so that layer wins; otherwise the newest layer for the package is used.
     * The package must appear as a whole token, at the start of the line or after '[' or a
     * space and followed by '/', so "com.game" never matches "com.game.lite" or "xcom.game".
     */
    fun pickLayer(list: String, packageName: String): String? {
        val token = Regex("(^|[\\[\\s])" + Regex.escape(packageName) + "/")
        val lines = list.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && token.containsMatchIn(it) }.toList()
        if (lines.isEmpty()) return null
        return lines.lastOrNull { it.startsWith("SurfaceView") && !it.contains("Background") }
            ?: lines.lastOrNull { !it.contains("Background") && !it.contains("Splash") }
            ?: lines.last()
    }

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>`: a refresh period line, then one line
     * per frame with desired present, actual present and frame ready times in nanoseconds.
     *
     * FPS counts the frames presented in the second before [nowNs] (both CLOCK_MONOTONIC),
     * so a game that freezes decays to 0 at once instead of repeating its last rate. Without
     * [nowNs] the second ends at the newest frame. When the history buffer is shorter than a
     * second (very high frame rates), the rate comes from the frames it does hold.
     * The low is the worst 1% of frame times.
     */
    fun parseLatency(output: String, nowNs: Long? = null): FpsReading? {
        val presents = output.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val parts = line.trim().split(WHITESPACE)
                if (parts.size < 3) null else parts[1].toLongOrNull()
            }
            .filter { it in 1 until PENDING }
            .toList()
            .sorted()
        if (presents.size < 3) return null
        val end = nowNs ?: presents.last()
        val start = end - SECOND_NS
        val window = presents.filter { it > start && it <= end }
        val fps = when {
            window.isEmpty() -> 0f
            presents.first() > start && window.size >= 2 ->
                (window.size - 1) * 1e9f / (window.last() - window.first()).coerceAtLeast(1L)
            else -> window.size.toFloat()
        }
        val intervals = presents.zipWithNext { a, b -> b - a }.filter { it > 0 }.sortedDescending()
        val worstCount = (intervals.size / 100).coerceAtLeast(1)
        val worst = intervals.take(worstCount).average()
        val low = if (fps > 0f && worst > 0) (1e9 / worst).toFloat() else 0f
        return FpsReading(fps.coerceIn(0f, 240f), low.coerceIn(0f, 240f))
    }
}

/** Reads the real frame rate of the game in front. Needs Shizuku; returns null without it. */
class FpsMeter {
    private var packageName: String? = null
    private var layer: String? = null
    private var misses = 0

    suspend fun sample(forPackage: String): FpsReading? {
        if (Shell.state.value != ShellState.Ready) return null
        if (forPackage != packageName) {
            packageName = forPackage
            layer = null
        }
        // A recreated SurfaceView gets a new layer name; the old one reads empty or frozen.
        if (layer == null || misses >= MAX_MISSES) {
            layer = Shell.listSurfaceFlingerLayers()?.let { FpsMath.pickLayer(it, forPackage) }
            misses = 0
        }
        val target = layer ?: return null
        // Taken before the call: every frame up to this instant is in the reply.
        val nowNs = System.nanoTime()
        val output = Shell.getSurfaceFlingerLatency(target) ?: return null
        val reading = FpsMath.parseLatency(output, nowNs)
        if (reading == null || reading.fps == 0f) misses++ else misses = 0
        return reading
    }

    private companion object {
        const val MAX_MISSES = 3
    }
}
