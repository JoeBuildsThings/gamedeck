package com.joebuildsthings.gamedeck.shell

import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shizuku starts this class in its own process with shell (uid 2000) privileges, the same
 * access as `adb shell`. It is never declared in the manifest and never runs in the app process.
 */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String?): String {
        if (command.isNullOrBlank()) return ""
        return runCatching {
            val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line -> synchronized(output) { output.append(line).append('\n') } }
                    }
                }
            }
            reader.start()
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.destroyForcibly()
            reader.join(500)
            synchronized(output) { output.toString() }
        }.getOrDefault("")
    }

    private companion object {
        const val TIMEOUT_SECONDS = 4L
    }
}
