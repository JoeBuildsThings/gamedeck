package com.joebuildsthings.gamedeck.shell

import android.os.ParcelFileDescriptor
import moe.shizuku.server.IRemoteProcess
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class CommandResult(val exitCode: Int, val output: String) {
    val ok: Boolean get() = exitCode == 0
}

/** Waits for one command that Shizuku started, and collects what it printed. Blocks. */
object RemoteCommand {
    private const val TIMED_OUT = -1
    private const val READER_JOIN_MS = 500L

    fun finish(process: IRemoteProcess, input: String?): CommandResult {
        ParcelFileDescriptor.AutoCloseOutputStream(process.outputStream).use { stdin ->
            if (input != null) stdin.write(input.toByteArray())
        }
        val printed = read(process.inputStream)
        val errors = read(process.errorStream)
        val finished = process.waitForTimeout(ShellPolicy.TIMEOUT_SECONDS, TimeUnit.SECONDS.name)
        val exit = if (finished) process.exitValue() else TIMED_OUT
        // Closes the pipes too, so neither reader can hang on a stuck command.
        if (!finished) process.destroy()
        return CommandResult(exit, printed() + errors())
    }

    private fun read(pipe: ParcelFileDescriptor): () -> String {
        val text = AtomicReference("")
        val reader = Thread {
            text.set(String(readCapped(ParcelFileDescriptor.AutoCloseInputStream(pipe), ShellPolicy.MAX_OUTPUT_BYTES)))
        }.apply {
            isDaemon = true
            start()
        }
        return {
            reader.join(READER_JOIN_MS)
            text.get()
        }
    }

    /** Keeps the first [maxBytes] bytes and drains the rest, so a chatty command never blocks on a full pipe. */
    fun readCapped(input: InputStream, maxBytes: Int): ByteArray {
        val kept = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        try {
            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    val room = maxBytes - kept.size()
                    if (room > 0) kept.write(buffer, 0, minOf(read, room))
                }
            }
        } catch (_: java.io.IOException) {
            // The command was stopped while it was still printing. What came before still counts.
        }
        return kept.toByteArray()
    }
}
