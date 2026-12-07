package com.joebuildsthings.gamedeck.shell

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class ProcessResult(val exitCode: Int, val output: String, val truncated: Boolean) {
    val ok: Boolean get() = exitCode == 0
}

/**
 * Runs one native binary with an explicit argument array: no shell, no string parsing.
 * Plain JVM code, so the output cap is unit tested without a device.
 */
object ProcessRunner {
    private const val TIMED_OUT = -1
    private const val READER_JOIN_MS = 500L

    fun run(
        argv: List<String>,
        timeoutSeconds: Long = ShellPolicy.TIMEOUT_SECONDS,
        maxBytes: Int = ShellPolicy.MAX_OUTPUT_BYTES
    ): ProcessResult {
        val process = ProcessBuilder(argv).redirectErrorStream(true).start()
        process.outputStream.close()
        val captured = AtomicReference(Captured(ByteArray(0), truncated = false))
        val reader = Thread { captured.set(readCapped(process.inputStream, maxBytes)) }.apply {
            isDaemon = true
            start()
        }
        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        reader.join(READER_JOIN_MS)
        val exit = if (finished) process.exitValue() else TIMED_OUT
        val out = captured.get()
        return ProcessResult(exit, String(out.bytes, Charsets.UTF_8), out.truncated)
    }

    class Captured(val bytes: ByteArray, val truncated: Boolean)

    /**
     * Keeps the first [maxBytes] bytes and drains the rest, so a chatty process never blocks
     * on a full pipe and a reply never grows past the Binder limit.
     */
    fun readCapped(input: InputStream, maxBytes: Int): Captured {
        val kept = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val buffer = ByteArray(8 * 1024)
        var truncated = false
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                val room = maxBytes - kept.size()
                if (room > 0) kept.write(buffer, 0, minOf(read, room))
                if (read > room) truncated = true
            }
        }
        return Captured(kept.toByteArray(), truncated)
    }
}
