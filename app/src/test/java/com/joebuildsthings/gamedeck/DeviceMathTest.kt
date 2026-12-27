package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceMathTest {

    @Test
    fun clock_returnsNullWhenNoCoresReadable() {
        val (pct, mhz) = DeviceMath.clock(0L, 0L, 0)
        assertNull(pct)
        assertNull(mhz)
    }

    @Test
    fun clock_calculatesAverageFrequencyAndPercentage() {
        val (pct, mhz) = DeviceMath.clock(
            currentKhz = 6_000_000L,
            maxKhz = 8_000_000L,
            cores = 4
        )
        assertEquals(75, pct)
        assertEquals(1500, mhz)
    }

    @Test
    fun clampCoordinate_keepsOverlayInsideViewportBounds() {
        assertEquals(0, DeviceMath.clampCoordinate(-50, 1080, 200))
        assertEquals(880, DeviceMath.clampCoordinate(1500, 1080, 200))
        assertEquals(400, DeviceMath.clampCoordinate(400, 1080, 200))
        assertEquals(0, DeviceMath.clampCoordinate(250, 100, 200))
    }
}
