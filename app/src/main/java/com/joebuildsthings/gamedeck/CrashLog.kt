package com.joebuildsthings.gamedeck

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures uncaught exceptions and caught service errors inside private filesDir
 * until the user explicitly clears the report.
 */
object CrashLog {

    private const val TAG = "GameDeckCrash"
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
        return try {
            file.readText().takeIf { it.isNotBlank() }
        } catch (e: IOException) {
            Log.w(TAG, "Reading the crash report failed", e)
            null
        }
    }

    fun clear(context: Context) {
        _latestCrash.value = null
        val file = File(context.filesDir, FILE_NAME)
        if (file.exists() && !file.delete()) Log.w(TAG, "Deleting the crash report failed")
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
        try {
            File(context.filesDir, FILE_NAME).writeText(report)
        } catch (e: IOException) {
            Log.e(TAG, "Writing the crash report failed", e)
        }
    }
}
