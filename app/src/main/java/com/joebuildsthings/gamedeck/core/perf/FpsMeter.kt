package com.joebuildsthings.gamedeck.core.perf

import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState

data class FpsReading(val fps: Float, val lowFps: Float)

/** Pure parsing helpers, unit tested. */
object FpsMath {
    private const val PENDING = Long.MAX_VALUE
    private const val SECOND_NS = 1_000_000_000L

    /**
     * Picks the game's render layer from `dumpsys SurfaceFlinger --list`. Games draw into a
     * SurfaceView, so that layer wins; otherwise the newest layer for the package is used.
     */
    fun pickLayer(list: String, packageName: String): String? {
        val lines = list.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && it.contains(packageName) }.toList()
        if (lines.isEmpty()) return null
        return lines.lastOrNull { it.startsWith("SurfaceView") && !it.contains("Background") }
            ?: lines.lastOrNull { !it.contains("Background") && !it.contains("Splash") }
            ?: lines.last()
    }

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>`: a refresh period line, then one line
     * per frame with desired present, actual present and frame ready times in nanoseconds.
     * FPS counts frames presented in the last second; the low is the worst 1% of frame times.
     */
    fun parseLatency(output: String, nowNs: Long? = null): FpsReading? {
        val presents = output.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 3) null else parts[1].toLongOrNull()
            }
            .filter { it in 1 until PENDING }
            .toList()
            .sorted()
        if (presents.size < 3) return null
        val last = presents.last()
        if (nowNs != null && nowNs - last > 2 * SECOND_NS) return FpsReading(0f, 0f)
        val window = presents.filter { it >= last - SECOND_NS }
        val span = (window.last() - window.first()).coerceAtLeast(1L)
        val fps = if (window.size >= 2) (window.size - 1) * 1e9f / span else 0f
        val intervals = presents.zipWithNext { a, b -> b - a }.filter { it > 0 }.sortedDescending()
        val worstCount = (intervals.size / 100).coerceAtLeast(1)
        val worst = intervals.take(worstCount).average()
        val low = if (worst > 0) (1e9 / worst).toFloat() else 0f
        return FpsReading(fps.coerceIn(0f, 240f), low.coerceIn(0f, 240f))
    }

    /** Layer names contain spaces, brackets and '#', so they must be shell quoted. */
    fun quote(layer: String): String = "'" + layer.replace("'", "'\\''") + "'"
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
        if (layer == null || misses >= 3) {
            layer = Shell.run("dumpsys SurfaceFlinger --list")?.let { FpsMath.pickLayer(it, forPackage) }
            misses = 0
        }
        val target = layer ?: return null
        val output = Shell.run("dumpsys SurfaceFlinger --latency " + FpsMath.quote(target)) ?: return null
        val reading = FpsMath.parseLatency(output, System.nanoTime())
        if (reading == null) misses++ else misses = 0
        return reading
    }
}
