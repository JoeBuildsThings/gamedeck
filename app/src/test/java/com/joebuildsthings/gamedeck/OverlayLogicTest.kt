package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.telemetry.DeviceMath
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.Warn
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayLogicTest {

    @Test
    fun passThroughAlpha_neverExceedsTheSystemTouchLimit() {
        assertEquals(0.8f, DeviceMath.passThroughAlpha(0.8f), 0f)
        assertEquals(0.5f, DeviceMath.passThroughAlpha(0.5f), 0f)
        assertEquals(0.8f, DeviceMath.passThroughAlpha(1f), 0f)
    }

    @Test
    fun heatFraction_spansAnOrdinaryPhonesRange() {
        assertEquals(0f, DeviceMath.heatFraction(20f), 0f)
        assertEquals(0.5f, DeviceMath.heatFraction(35f), 0.0001f)
        assertEquals(1f, DeviceMath.heatFraction(50f), 0f)
    }

    @Test
    fun headroomColor_escalatesNearThrottling() {
        assertEquals(Signature, headroomColor(0.3f))
        assertEquals(Warn, headroomColor(0.75f))
        assertEquals(Danger, headroomColor(0.95f))
    }
}
