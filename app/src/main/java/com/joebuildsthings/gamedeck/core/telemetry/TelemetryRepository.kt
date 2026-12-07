package com.joebuildsthings.gamedeck.core.telemetry

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.PowerManager
import android.view.Display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt

data class TelemetrySnapshot(
    val displayHz: Int = 60,
    /** Current clock as a share of max clock. Not CPU load: apps cannot read load since Android 8. */
    val cpuClockPercent: Int? = null,
    val cpuAvgMhz: Int? = null,
    val ramLoadPercent: Int = 0,
    val ramUsedGb: String = "0.0",
    val ramTotalGb: String = "0.0",
    val batteryTempC: Float = 0f,
    val batteryPercent: Int = 0,
    /** PowerManager.THERMAL_STATUS_* value. */
    val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
    /** 1.0 means the device is at its throttling threshold. Null when the device does not report it. */
    val thermalHeadroom: Float? = null
) {
    val formattedTempC: String
        get() = String.format(Locale.US, "%.1f", batteryTempC)

    val cpuGhz: String?
        get() = cpuAvgMhz?.let { String.format(Locale.US, "%.2f", it / 1000f) }

    /** Headroom when available, otherwise a battery temperature estimate on a 25 to 45 °C scale. */
    val heatFraction: Float
        get() = TelemetryMath.heatFraction(thermalHeadroom, batteryTempC)
}

object TelemetryMath {
    fun computeCpuLoad(curFreqSumKhz: Long, maxFreqSumKhz: Long, readableCores: Int): Pair<Int?, Int?> {
        if (readableCores <= 0 || maxFreqSumKhz <= 0L || curFreqSumKhz < 0L) {
            return null to null
        }
        val pct = ((curFreqSumKhz * 100L) / maxFreqSumKhz).toInt().coerceIn(1, 100)
        val avgMhz = ((curFreqSumKhz / readableCores) / 1000L).toInt().coerceAtLeast(0)
        return pct to avgMhz
    }

    fun clampCoordinate(value: Int, containerLength: Int, viewLength: Int): Int {
        val maxPos = (containerLength - viewLength.coerceAtLeast(1)).coerceAtLeast(0)
        return value.coerceIn(0, maxPos)
    }

    fun heatFraction(headroom: Float?, batteryTempC: Float): Float =
        if (headroom != null && !headroom.isNaN()) {
            headroom.coerceIn(0f, 1f)
        } else {
            ((batteryTempC - 25f) / 20f).coerceIn(0f, 1f)
        }

    fun thermalLabel(status: Int): String = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> "Normal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Unknown"
    }

    /**
     * Android 12 blocks touches that pass through another app's overlay unless the window's
     * alpha is at or below InputManager.getMaximumObscuringOpacityForTouch(). The reticle sits
     * where players tap, so it must stay under that limit.
     */
    fun passThroughAlpha(maxObscuringOpacity: Float): Float =
        minOf(maxObscuringOpacity, 0.8f).coerceIn(0f, 1f)
}

object TelemetryRepository {

    private val _snapshot = MutableStateFlow(TelemetrySnapshot())
    val snapshot: StateFlow<TelemetrySnapshot> = _snapshot.asStateFlow()

    suspend fun sample(context: Context): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext

        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMem = memInfo.totalMem.coerceAtLeast(1L)
        val usedMem = (totalMem - memInfo.availMem).coerceAtLeast(0L)
        val ramPct = ((usedMem * 100L) / totalMem).toInt().coerceIn(0, 100)
        val gbDivisor = 1024f * 1024f * 1024f

        val battIntent = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawTemp = battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10f
        val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battPct = if (scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0

        val dm = appCtx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val hz = dm.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.roundToInt()?.coerceIn(30, 240) ?: 60

        // Thermal status and headroom need no permission (API 29 and 30). Headroom returns NaN
        // when polled faster than once a second, so the last good value is kept.
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val status = pm.currentThermalStatus
        val freshHeadroom = pm.getThermalHeadroom(0)
        val headroom = freshHeadroom?.takeUnless { it.isNaN() } ?: _snapshot.value.thermalHeadroom

        val (clockPct, avgMhz) = readCpuFreqOrNull()

        val next = TelemetrySnapshot(
            displayHz = hz,
            cpuClockPercent = clockPct,
            cpuAvgMhz = avgMhz,
            ramLoadPercent = ramPct,
            ramUsedGb = String.format(Locale.US, "%.1f", usedMem / gbDivisor),
            ramTotalGb = String.format(Locale.US, "%.1f", totalMem / gbDivisor),
            batteryTempC = tempC,
            batteryPercent = battPct,
            thermalStatus = status,
            thermalHeadroom = headroom
        )
        _snapshot.value = next
        next
    }

    private fun readCpuFreqOrNull(): Pair<Int?, Int?> {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        var curSum = 0L
        var maxSum = 0L
        var readableCores = 0
        for (i in 0 until coreCount) {
            val cur = readLongSysfs("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            val max = readLongSysfs("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq")
            if (cur != null && max != null && max > 0L) {
                curSum += cur
                maxSum += max
                readableCores++
            }
        }
        return TelemetryMath.computeCpuLoad(curSum, maxSum, readableCores)
    }

    private fun readLongSysfs(path: String): Long? {
        val file = File(path)
        if (!file.canRead()) return null
        // Cores go offline between canRead() and the read; such a core is simply skipped.
        return try {
            file.readText().trim().toLongOrNull()
        } catch (_: IOException) {
            null
        }
    }
}
