package com.joebuildsthings.gamedeck

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures uncaught exceptions from Application startup and any caught errors
 * inside OverlayService, persisting the full stack trace to filesDir (and a
 * mirror copy in getExternalFilesDir) until the user explicitly clears it.
 */
object CrashLog {

    private const val FILE_NAME = "last_crash.txt"
    private var installed = false

    private val _latestCrash = MutableStateFlow<String?>(null)
    val latestCrash: StateFlow<String?> = _latestCrash.asStateFlow()

    fun install(context: Context) {
        val appContext = context.applicationContext
        if (_latestCrash.value == null) {
            _latestCrash.value = read(appContext)
        }
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            writeReport(appContext, "UNCAUGHT [${thread.name}]", error)
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, tag: String, error: Throwable) {
        writeReport(context.applicationContext, "CAUGHT [$tag]", error)
    }

    fun read(context: Context): String? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun clear(context: Context) {
        _latestCrash.value = null
        runCatching { File(context.filesDir, FILE_NAME).delete() }
        runCatching { context.getExternalFilesDir(null)?.let { File(it, FILE_NAME).delete() } }
    }

    private fun writeReport(context: Context, source: String, error: Throwable) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val report = buildString {
            appendLine("Time: $timestamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Source: $source")
            appendLine()
            appendLine(error.stackTraceToString())
        }
        _latestCrash.value = report
        runCatching { File(context.filesDir, FILE_NAME).writeText(report) }
        runCatching {
            context.getExternalFilesDir(null)?.let { dir ->
                File(dir, FILE_NAME).writeText(report)
            }
        }
    }
}
