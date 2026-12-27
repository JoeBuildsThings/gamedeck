package com.joebuildsthings.gamedeck.core.telemetry

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/** One look at the phone. Fields that a phone does not report are null. */
data class DeviceReading(
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    /** PowerManager.THERMAL_STATUS_* value. */
    val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
    /** Average clock of the readable cores. Not CPU load: apps cannot read load since Android 8. */
    val cpuMhz: Int? = null,
    val cpuClockPercent: Int? = null,
    val ramPercent: Int? = null
)

/**
 * Battery and heat, pushed by Android, so nothing is polled while a game runs. Clock and memory are
 * not pushed; [readAll] reads them, and is called only while a screen shows them.
 */
class DeviceMonitor(context: Context) {

    private val app = context.applicationContext
    private val power = app.getSystemService(PowerManager::class.java)
    private val activity = app.getSystemService(ActivityManager::class.java)
    private val memory = ActivityManager.MemoryInfo()
    private var clocks: List<Pair<File, Long>>? = null
    private var started = false
    private var onChange: (DeviceReading) -> Unit = {}

    @Volatile
    var latest: DeviceReading = DeviceReading()
        private set

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onBattery(intent)
    }
    private val thermal = PowerManager.OnThermalStatusChangedListener { status ->
        update(latest.copy(thermalStatus = status))
    }

    /** Starts listening. [onChange] runs on the main thread. Safe to call twice. */
    fun start(onChange: (DeviceReading) -> Unit = {}) {
        this.onChange = onChange
        if (started) return
        started = true
        // The broadcast is sticky, so the current values arrive with the registration.
        ContextCompat.registerReceiver(app, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
            ?.let(::onBattery)
        power?.addThermalStatusListener(app.mainExecutor, thermal)
    }

    /** Stops listening. Safe to call twice. */
    fun stop() {
        onChange = {}
        if (!started) return
        started = false
        app.unregisterReceiver(battery)
        power?.removeThermalStatusListener(thermal)
    }

    /** The pushed values plus a fresh look at clock and memory. Never on the main thread. */
    fun readAll(): DeviceReading {
        activity?.getMemoryInfo(memory)
        val (percent, mhz) = readClock()
        return latest.copy(
            cpuMhz = mhz,
            cpuClockPercent = percent,
            ramPercent = DeviceMath.usedPercent(memory.totalMem, memory.availMem)
        )
    }

    private fun onBattery(intent: Intent) {
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        update(
            latest.copy(
                batteryPercent = if (scale > 0) (level * 100f / scale).roundToInt().coerceIn(0, 100) else 0,
                batteryTempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
            )
        )
    }

    private fun update(next: DeviceReading) {
        if (next == latest) return
        latest = next
        onChange(next)
    }

    /** Files that cannot be read are found once and never tried again. */
    private fun readClock(): Pair<Int?, Int?> {
        val files = clocks ?: (0 until Runtime.getRuntime().availableProcessors().coerceIn(1, 16)).mapNotNull { i ->
            val max = readLong(File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq")) ?: return@mapNotNull null
            File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").takeIf { it.canRead() }?.let { it to max }
        }.also { clocks = it }
        var current = 0L
        var most = 0L
        var cores = 0
        for ((file, max) in files) {
            // A core that is offline right now is simply skipped.
            val now = readLong(file) ?: continue
            current += now
            most += max
            cores++
        }
        return DeviceMath.clock(current, most, cores)
    }

    private fun readLong(file: File): Long? = try {
        if (file.canRead()) file.readText().trim().toLongOrNull() else null
    } catch (_: IOException) {
        null
    }
}

/** Pure, unit tested. */
object DeviceMath {
    /** Clock as a share of the maximum, and the average in MHz. */
    fun clock(currentKhz: Long, maxKhz: Long, cores: Int): Pair<Int?, Int?> {
        if (cores <= 0 || maxKhz <= 0L || currentKhz < 0L) return null to null
        return ((currentKhz * 100L) / maxKhz).toInt().coerceIn(1, 100) to ((currentKhz / cores) / 1000L).toInt()
    }

    fun usedPercent(total: Long, available: Long): Int? =
        if (total <= 0L) null else (((total - available).coerceAtLeast(0L) * 100L) / total).toInt().coerceIn(0, 100)

    /** Battery temperature on a 25 to 45 degree scale, for the heat tile. */
    fun heatFraction(tempC: Float): Float = ((tempC - 25f) / 20f).coerceIn(0f, 1f)

    /** Keeps a window of [viewLength] inside [containerLength]. */
    fun clampCoordinate(value: Int, containerLength: Int, viewLength: Int): Int =
        value.coerceIn(0, (containerLength - viewLength.coerceAtLeast(1)).coerceAtLeast(0))

    /**
     * Android 12 blocks touches that pass through another app's overlay unless the window's alpha is
     * at or below InputManager.getMaximumObscuringOpacityForTouch(). The reticle sits where players
     * tap, so it stays under that limit.
     */
    fun passThroughAlpha(maxObscuringOpacity: Float): Float = minOf(maxObscuringOpacity, 0.8f).coerceIn(0f, 1f)
}
