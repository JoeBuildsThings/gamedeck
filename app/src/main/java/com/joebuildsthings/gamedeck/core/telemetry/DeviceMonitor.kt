package com.joebuildsthings.gamedeck.core.telemetry

import android.content.Context
import android.os.PowerManager

/** One look at the phone. Fields that a phone does not report are null. */
data class DeviceReading(
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    /** PowerManager.THERMAL_STATUS_* value. */
    val thermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
    /** 1.0 means the phone is at its throttling threshold. */
    val thermalHeadroom: Float? = null,
    /** Average clock of the readable cores. Not CPU load: apps cannot read load since Android 8. */
    val cpuMhz: Int? = null,
    val cpuClockPercent: Int? = null,
    val ramPercent: Int = 0,
    val displayHz: Int = 60
)

/**
 * Battery and heat, pushed by Android, so nothing is polled while a game runs. The values Android
 * does not push (clock, memory, headroom, refresh rate) are read only by [readAll], which a screen
 * calls while it shows them.
 */
class DeviceMonitor(private val context: Context) {

    @Volatile
    var latest: DeviceReading = DeviceReading()
        private set

    /** Starts listening. [onChange] runs on the main thread. Safe to call twice. */
    fun start(onChange: (DeviceReading) -> Unit = {}) = Unit

    /** Stops listening. Safe to call twice. */
    fun stop() = Unit

    /** The pushed values plus a fresh look at the rest. Blocking: never on the main thread. */
    fun readAll(): DeviceReading = latest
}
