package com.joebuildsthings.gamedeck.core.frames

/** Pure parsing of the compositor's replies, unit tested. */
object FrameTimes {
    private const val PENDING = Long.MAX_VALUE
    private const val SECOND_NS = 1_000_000_000L
    private const val NEWEST = 36

    // Android 15 and 16 wrap each name: "RequestedLayerState{<name> parentId=12 z=1 layerStack=0}".
    private const val WRAP = "RequestedLayerState{"
    private val DETAILS = Regex(" (parentId=|relativeParentId=|mirrorId=|!handle|z=|layerStack=).*$")

    /** The bare name that a latency request expects, whatever this Android version prints. */
    fun layerName(line: String): String {
        val text = line.trim()
        if (!text.startsWith(WRAP)) return text
        return text.removePrefix(WRAP).removeSuffix("}").replace(DETAILS, "")
    }

    /**
     * The layers a game may be drawing in, best guess first. Games draw into a SurfaceView, so those
     * lead, newest first. The package must appear as a whole token, at the start or after '[' or a
     * space and followed by '/', so "com.game" never matches "com.game.lite" or "xcom.game".
     */
    fun pickLayers(list: String, packageName: String): List<String> {
        val token = Regex("(^|[\\[\\s])" + Regex.escape(packageName) + "/")
        val names = list.lineSequence().map(::layerName)
            .filter { it.isNotEmpty() && token.containsMatchIn(it) && !it.contains("Background") }
            .toList().asReversed()
        val (surfaces, windows) = names.partition { it.startsWith("SurfaceView") }
        // The layer that holds the pixels has the most precise name; its containers have no frames.
        return surfaces.sortedByDescending { it.contains("BLAST") } +
            windows.filter { !it.contains("Splash") && !it.startsWith("ActivityRecord") }
    }

    /**
     * Parses a latency reply: a refresh period line, then one line per frame with desired present,
     * actual present and frame ready times in nanoseconds.
     *
     * FPS counts the frames presented in the second before [nowNs] (both CLOCK_MONOTONIC), so a game
     * that freezes decays to 0 at once instead of repeating its last rate. Without [nowNs] the second
     * ends at the newest frame. When the history is shorter than a second (very high frame rates),
     * the rate comes from the frames it does hold. The low is the worst 1% of frame times.
     */
    fun parseLatency(output: String, nowNs: Long? = null): FpsReading? {
        val presents = presentTimes(output)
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
        val worst = intervals.take((intervals.size / 100).coerceAtLeast(1)).average()
        val low = if (fps > 0f && worst > 0) (1e9 / worst).toFloat() else 0f
        // A frozen game has no new frames to show.
        val newest = if (fps > 0f) presents.takeLast(NEWEST + 1).zipWithNext { a, b -> (b - a) / 1e6f }.filter { it > 0f } else emptyList()
        return FpsReading(fps.coerceIn(0f, 240f), low.coerceIn(0f, 240f), newest)
    }

    /**
     * The middle column of every complete line after the first, sorted. Read by hand because this
     * runs every second beside a game, and splitting 128 lines cost more than all the rest together.
     */
    private fun presentTimes(output: String): List<Long> {
        val times = ArrayList<Long>(128)
        var at = output.indexOf('\n') + 1
        if (at == 0) return times
        while (at < output.length) {
            var column = 0
            var middle = -1L
            while (at < output.length && output[at] != '\n') {
                if (output[at].isWhitespace()) {
                    at++
                    continue
                }
                var value = 0L
                var valid = true
                while (at < output.length && !output[at].isWhitespace()) {
                    val digit = output[at] - '0'
                    if (digit !in 0..9) valid = false else value = if (value > (PENDING - digit) / 10) PENDING else value * 10 + digit
                    at++
                }
                if (column == 1) middle = if (valid) value else -1L
                column++
            }
            at++
            if (column >= 3 && middle in 1 until PENDING) times.add(middle)
        }
        times.sort()
        return times
    }
}
