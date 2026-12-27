package com.joebuildsthings.gamedeck.core.tools

/** In game stopwatch. Lives outside the panel, so closing the panel does not reset it. */
class Stopwatch {
    var running: Boolean = false
        private set
    private var accumulatedMs = 0L
    private var startedAtMs = 0L

    /** True once it was started and until it is reset. */
    val isUsed: Boolean get() = running || accumulatedMs > 0L

    fun elapsedMs(nowMs: Long): Long =
        accumulatedMs + if (running) (nowMs - startedAtMs).coerceAtLeast(0L) else 0L

    fun toggle(nowMs: Long) {
        if (running) accumulatedMs = elapsedMs(nowMs) else startedAtMs = nowMs
        running = !running
    }

    fun reset() {
        accumulatedMs = 0L
        startedAtMs = 0L
        running = false
    }
}
