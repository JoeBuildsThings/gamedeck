package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.Warn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayLogicTest {

    @Test
    fun profiles_pollFasterAsTheyGetMoreAggressive() {
        assertTrue(PerfProfile.ECO.pollMs > PerfProfile.BALANCED.pollMs)
        assertTrue(PerfProfile.BALANCED.pollMs > PerfProfile.FAST.pollMs)
        // Faster than ~1.3 Hz costs battery with no visible gain, and thermal headroom
        // returns NaN when polled more than once a second anyway.
        assertTrue(PerfProfile.entries.all { it.pollMs >= 750L })
    }

    @Test
    fun passThroughAlpha_neverExceedsTheSystemTouchLimit() {
        assertEquals(0.8f, TelemetryMath.passThroughAlpha(0.8f), 0f)
        assertEquals(0.5f, TelemetryMath.passThroughAlpha(0.5f), 0f)
        assertEquals(0.8f, TelemetryMath.passThroughAlpha(1f), 0f)
    }

    @Test
    fun heatFraction_prefersHeadroomAndFallsBackToBatteryTemp() {
        assertEquals(0.4f, TelemetryMath.heatFraction(0.4f, 44f), 0f)
        assertEquals(1f, TelemetryMath.heatFraction(1.3f, 30f), 0f)
        assertEquals(0.5f, TelemetryMath.heatFraction(null, 35f), 0.0001f)
        assertEquals(0.5f, TelemetryMath.heatFraction(Float.NaN, 35f), 0.0001f)
        assertEquals(0f, TelemetryMath.heatFraction(null, 20f), 0f)
    }

    @Test
    fun thermalLabel_mapsPlatformStatuses() {
        assertEquals("Normal", TelemetryMath.thermalLabel(0))
        assertEquals("Severe", TelemetryMath.thermalLabel(3))
        assertEquals("Unknown", TelemetryMath.thermalLabel(99))
    }

    @Test
    fun headroomColor_escalatesNearThrottling() {
        assertEquals(Signature, headroomColor(0.3f))
        assertEquals(Warn, headroomColor(0.75f))
        assertEquals(Danger, headroomColor(0.95f))
    }
}
