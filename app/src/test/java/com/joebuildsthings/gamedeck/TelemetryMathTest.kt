package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelemetryMathTest {

    @Test
    fun computeCpuLoad_returnsNullWhenNoCoresReadable() {
        val (pct, mhz) = TelemetryMath.computeCpuLoad(0L, 0L, 0)
        assertNull(pct)
        assertNull(mhz)
    }

    @Test
    fun computeCpuLoad_calculatesAverageFrequencyAndPercentage() {
        val (pct, mhz) = TelemetryMath.computeCpuLoad(
            curFreqSumKhz = 6_000_000L,
            maxFreqSumKhz = 8_000_000L,
            readableCores = 4
        )
        assertEquals(75, pct)
        assertEquals(1500, mhz)
    }

    @Test
    fun clampCoordinate_keepsOverlayInsideViewportBounds() {
        assertEquals(0, TelemetryMath.clampCoordinate(-50, 1080, 200))
        assertEquals(880, TelemetryMath.clampCoordinate(1500, 1080, 200))
        assertEquals(400, TelemetryMath.clampCoordinate(400, 1080, 200))
        assertEquals(0, TelemetryMath.clampCoordinate(250, 100, 200))
    }
}
