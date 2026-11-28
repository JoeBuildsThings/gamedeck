package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.ui.theme.AccentRed
import com.joebuildsthings.gamedeck.ui.theme.CyberCyan
import com.joebuildsthings.gamedeck.ui.theme.WarnAmber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameBarLogicTest {

    @Test
    fun profiles_pollFasterAsTheyGetMoreAggressive() {
        assertTrue(PerfProfile.ECO.pollMs > PerfProfile.BALANCED.pollMs)
        assertTrue(PerfProfile.BALANCED.pollMs > PerfProfile.OVERDRIVE.pollMs)
        // Never hammer sysfs faster than ~1.3Hz; it costs battery for no visible gain.
        assertTrue(PerfProfile.entries.all { it.pollMs >= 750L })
    }

    @Test
    fun thermalColor_rampsFromAccentToAmberToRed() {
        assertEquals(CyberCyan, thermalColor(32f, CyberCyan))
        assertEquals(WarnAmber, thermalColor(40f, CyberCyan))
        assertEquals(AccentRed, thermalColor(46f, CyberCyan))
    }
}
