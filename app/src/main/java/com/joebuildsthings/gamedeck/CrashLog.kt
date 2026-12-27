package com.joebuildsthings.gamedeck

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import com.joebuildsthings.gamedeck.core.crash.CrashRetention
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** One saved report from the crash history. */
data class CrashEntry(val fileName: String, val timeMs: Long, val source: String, val text: String) {
    /** The first line of the stack trace, which names the exception. */
    val firstErrorLine: String
        get() {
            val lines = text.lines()
            val blank = lines.indexOfFirst { it.isBlank() }
            return lines.drop(blank + 1).firstOrNull { it.isNotBlank() }?.trim() ?: source
        }
}

/**
 * Keeps a rolling history of crash and caught error reports inside private filesDir, each
 * with the app's own recent logcat, so the user can read them without a computer.
 */
object CrashLog {

    private const val TAG = "GameDeckCrash"
    private const val LEGACY_FILE = "last_crash.txt"
    private const val DIR = "crash_logs"
    /** Source line of a report about an exit that was not a crash. */
    const val CLOSED_BY_ANDROID = "CLOSED BY ANDROID"
    private const val SEEN_FILE = "crash_logs_seen.txt"
    private const val KEEP = 20
    private const val LOGCAT_BUDGET_MS = 2000L
    private const val LOGCAT_MAX_BYTES = 64 * 1024
    private const val LOGCAT_MARKER = "\nLogcat\n"

    @Volatile private var installed = false
    private val lock = Any()

    private val _latestCrash = MutableStateFlow<String?>(null)
    /** The newest report the user has not dismissed yet. */
    val latestCrash: StateFlow<String?> = _latestCrash.asStateFlow()

    // Epoch of the history file whose report latestCrash holds; guarded by lock.
    private var displayedEpoch: Long? = null

    private val _count = MutableStateFlow(0)
    /** How many reports the history holds. */
    val count: StateFlow<Int> = _count.asStateFlow()

    private val _revision = MutableStateFlow(0)
    /** Bumped on every change to the history, including logcat being appended to a report. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    /** The part of a report before its logcat section: header and stack trace. */
    fun withoutLogcat(text: String): String = text.substringBefore(LOGCAT_MARKER).trimEnd()

    // Caught errors gather logcat here, off the thread that hit the error.
    private val background: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "GameDeckCrashLog").apply { isDaemon = true } }
    }

    fun install(context: Context) {
        val appContext = context.applicationContext
        if (installed) return
        installed = true
        try {
            synchronized(lock) {
                migrateLegacy(appContext)
                refreshState(appContext)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Loading the crash history failed", e)
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Never throw from here, and always hand the crash on to the system.
            try {
                val now = System.currentTimeMillis()
                val report = buildReport(now, "UNCAUGHT [${thread.name}]", error)
                // The stack trace reaches disk first; logcat is added once read.
                val file = save(appContext, now, report)
                appendLogcat(file, report, logcatSection())
            } catch (t: Throwable) {
                try {
                    Log.e(TAG, "Saving the crash report failed", t)
                } catch (ignored: Throwable) {
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /**
     * Records a caught error. The stack trace is saved at once, so a process killed right after
     * still leaves it on disk; logcat is read and appended in the background. With [notify], a
     * notification points the user to the logs once logcat is in.
     */
    fun record(context: Context, tag: String, error: Throwable, notify: Boolean = false) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val source = "CAUGHT [$tag]"
        val report = try {
            buildReport(now, source, error)
        } catch (e: Exception) {
            Log.e(TAG, "Building the crash report failed", e)
            return
        }
        val file = try {
            save(appContext, now, report)
        } catch (e: Exception) {
            Log.e(TAG, "Saving the crash report failed", e)
            null
        }
        val task = Runnable {
            try {
                appendLogcat(file, report, logcatSection())
            } catch (t: Throwable) {
                Log.e(TAG, "Adding logcat to the crash report failed", t)
            }
            try {
                if (notify) GameDeckNotifications.showError(appContext, source)
            } catch (t: Throwable) {
                Log.e(TAG, "Posting the error notification failed", t)
            }
        }
        try {
            background.execute(task)
        } catch (e: Exception) {
            Log.w(TAG, "Crash log thread unavailable, report saved without logcat", e)
        }
    }

    /** Every saved report, newest first. Reads files, so call it off the main thread. */
    fun all(context: Context): List<CrashEntry> = synchronized(lock) {
        val dir = historyDir(context)
        historyNames(dir)
            .mapNotNull { name -> CrashRetention.epochOf(name)?.let { name to it } }
            .sortedByDescending { it.second }
            .mapNotNull { (name, time) ->
                try {
                    val text = File(dir, name).readText()
                    val source = text.lineSequence().firstOrNull { it.startsWith("Source: ") }
                        ?.removePrefix("Source: ")?.trim() ?: "Unknown"
                    CrashEntry(name, time, source, text)
                } catch (e: Exception) {
                    Log.w(TAG, "Reading $name failed", e)
                    null
                }
            }
    }

    /** Deletes the whole history. */
    fun clearAll(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val dir = historyDir(appContext)
            historyNames(dir).forEach { name ->
                if (CrashRetention.epochOf(name) != null && !File(dir, name).delete()) Log.w(TAG, "Deleting $name failed")
            }
            _latestCrash.value = null
            displayedEpoch = null
            _count.value = countIn(dir)
            _revision.value = _revision.value + 1
        }
    }

    /** Closes the crash dialog; the report stays in the history. */
    fun markRead(context: Context) {
        val appContext = context.applicationContext
        try {
            synchronized(lock) {
                // Mark the report that was shown, not whatever is newest by now.
                val shown = displayedEpoch
                _latestCrash.value = null
                displayedEpoch = null
                if (shown == null) return
                File(appContext.filesDir, SEEN_FILE).writeText(shown.toString())
            }
        } catch (e: Exception) {
            Log.w(TAG, "Saving the read marker failed", e)
        }
    }

    /** Rereads the history, which the overlay process writes to as well. Call it off the main thread. */
    fun refresh(context: Context) {
        try {
            synchronized(lock) { refreshState(context.applicationContext) }
            _revision.value = _revision.value + 1
        } catch (e: Exception) {
            Log.w(TAG, "Rereading the crash history failed", e)
        }
    }

    /** Adds a report about something that already happened, such as Android closing a process. */
    fun recordNote(context: Context, timeMs: Long, source: String, body: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timeMs))
        val report = "Time: $stamp\nDevice: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})\n" +
            "App: ${BuildConfig.VERSION_NAME}\nSource: $source\n\n$body\n"
        synchronized(lock) {
            val dir = historyDir(context.applicationContext)
            if (!dir.isDirectory && !dir.mkdirs()) return
            var epoch = timeMs
            while (File(dir, CrashRetention.fileName(epoch)).exists()) epoch++
            File(dir, CrashRetention.fileName(epoch)).writeText(report)
            prune(dir)
            _count.value = countIn(dir)
            _revision.value = _revision.value + 1
        }
    }

    private fun processLabel(): String =
        if (Application.getProcessName().endsWith(":overlay")) "overlay" else "lobby"

    private fun buildReport(timeMs: Long, source: String, error: Throwable): String {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timeMs))
        return buildString {
            appendLine("Time: $timestamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("App: ${BuildConfig.VERSION_NAME}")
            appendLine("Source: $source")
            appendLine("Process: ${processLabel()}")
            appendLine()
            appendLine(error.stackTraceToString())
        }
    }

    /** Writes a new history file and returns it, or null when writing failed. */
    private fun save(context: Context, timeMs: Long, report: String): File? =
        synchronized(lock) {
            val dir = historyDir(context)
            var saved: File? = null
            try {
                if (!dir.isDirectory && !dir.mkdirs()) Log.e(TAG, "Creating the crash history folder failed")
                // Always newer than every saved name, even if the clock went backwards, so the
                // newest report is never pruned first or hidden behind the read marker.
                val epoch = maxOf(timeMs, (newestEpoch(dir) ?: -1L) + 1L)
                val file = File(dir, CrashRetention.fileName(epoch))
                file.writeText(report)
                saved = file
                displayedEpoch = epoch
                prune(dir)
            } catch (e: Exception) {
                Log.e(TAG, "Writing the crash report failed", e)
            }
            _latestCrash.value = report
            _count.value = countIn(dir)
            _revision.value = _revision.value + 1
            saved
        }

    /** Adds the logcat section to a saved report, unless the user cleared it meanwhile. */
    private fun appendLogcat(file: File?, report: String, section: String) {
        synchronized(lock) {
            if (file != null && file.exists()) {
                try {
                    file.appendText(section)
                } catch (e: Exception) {
                    Log.e(TAG, "Adding logcat to the crash report failed", e)
                }
            }
            // Keep the dialog in step, but only if it still shows this same report.
            if (_latestCrash.value == report) _latestCrash.value = report + section
            _revision.value = _revision.value + 1
        }
    }

    private fun prune(dir: File) {
        CrashRetention.toDelete(historyNames(dir), KEEP).forEach { name ->
            if (!File(dir, name).delete()) Log.w(TAG, "Deleting old report $name failed")
        }
    }

    /** Moves the single report older versions kept into the history. */
    private fun migrateLegacy(context: Context) {
        val legacy = File(context.filesDir, LEGACY_FILE)
        if (!legacy.exists()) return
        val text = legacy.readText()
        if (text.isNotBlank()) {
            val dir = historyDir(context)
            if (!dir.isDirectory && !dir.mkdirs()) Log.e(TAG, "Creating the crash history folder failed")
            val stamp = legacy.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            val epoch = maxOf(stamp, (newestEpoch(dir) ?: -1L) + 1L)
            File(dir, CrashRetention.fileName(epoch)).writeText(text)
            prune(dir)
        }
        if (!legacy.delete()) Log.w(TAG, "Deleting the old crash report failed")
    }

    private fun refreshState(context: Context) {
        val dir = historyDir(context)
        _count.value = countIn(dir)
        val newest = newestEpoch(dir)
        val seen = try {
            File(context.filesDir, SEEN_FILE).takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        }
        val unread = if (newest != null && newest > seen) {
            File(dir, CrashRetention.fileName(newest)).readText()
                // Exits that Android decided on wait quietly in the logs; only crashes interrupt.
                .takeIf { it.isNotBlank() && !it.contains("Source: $CLOSED_BY_ANDROID") }
        } else {
            null
        }
        _latestCrash.value = unread
        displayedEpoch = if (unread != null) newest else null
    }

    private fun historyDir(context: Context) = File(context.filesDir, DIR)

    private fun historyNames(dir: File): List<String> = dir.list()?.toList() ?: emptyList()

    private fun countIn(dir: File): Int = historyNames(dir).count { CrashRetention.epochOf(it) != null }

    private fun newestEpoch(dir: File): Long? = historyNames(dir).mapNotNull { CrashRetention.epochOf(it) }.maxOrNull()

    private fun logcatSection(): String {
        val body = try {
            captureLogcat()
        } catch (t: Throwable) {
            "Logcat unavailable: ${t.message ?: t.javaClass.simpleName}\n"
        }
        return "$LOGCAT_MARKER\n$body"
    }

    /**
     * Reads this process's recent logcat. Reading needs no permission for our own pid. The read
     * runs on a helper thread so a stuck logcat can never hold us past the budget.
     */
    private fun captureLogcat(): String {
        val process = ProcessBuilder(
            "logcat", "-d", "-v", "threadtime", "-t", "300", "--pid=${android.os.Process.myPid()}"
        ).redirectErrorStream(true).start()
        val out = ByteArrayOutputStream()
        val reader = Thread({
            try {
                process.inputStream.use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        synchronized(out) {
                            out.write(buf, 0, n)
                            // Keep only the newest part; the lines nearest the error matter most.
                            if (out.size() > LOGCAT_MAX_BYTES * 2) {
                                val all = out.toByteArray()
                                out.reset()
                                out.write(all, all.size - LOGCAT_MAX_BYTES, LOGCAT_MAX_BYTES)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // The stream closes when the process is destroyed after the budget.
            }
        }, "GameDeckLogcat")
        reader.isDaemon = true
        reader.start()
        try {
            reader.join(LOGCAT_BUDGET_MS)
        } finally {
            process.destroy()
        }
        val timedOut = reader.isAlive
        var bytes = synchronized(out) { out.toByteArray() }
        val cut = bytes.size > LOGCAT_MAX_BYTES
        if (cut) bytes = bytes.copyOfRange(bytes.size - LOGCAT_MAX_BYTES, bytes.size)
        var text = String(bytes, Charsets.UTF_8)
        // A cut starts mid line; drop the partial line.
        if (cut) text = text.substringAfter('\n', text)
        return buildString {
            if (text.isBlank()) {
                appendLine("Logcat returned nothing")
            } else {
                append(text)
                if (!text.endsWith("\n")) appendLine()
            }
            if (cut) appendLine("Older lines left out to stay under 64 KB")
            if (timedOut) appendLine("Logcat stopped after 2 seconds")
        }
    }
}
