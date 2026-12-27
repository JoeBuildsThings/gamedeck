package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.tools.Stopwatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameModeLogicTest {

    @Test
    fun library_addsManualAppsAndDropsRemovedGames() {
        val result = GameLibrary.merge(
            detected = setOf("com.a.game", "com.b.game"),
            added = setOf("com.c.emulator"),
            hidden = setOf("com.b.game")
        )
        assertEquals(setOf("com.a.game", "com.c.emulator"), result)
    }

    @Test
    fun library_manualAddWinsOverHidden() {
        val result = GameLibrary.merge(setOf("com.a.game"), added = setOf("com.a.game"), hidden = setOf("com.a.game"))
        assertTrue("com.a.game" in result)
    }

    @Test
    fun playTime_formatsShortAndLongSessions() {
        assertEquals("Under 1m", PlayTime.format(30_000))
        assertEquals("35m", PlayTime.format(35 * 60_000L))
        assertEquals("2h 14m", PlayTime.format((2 * 60 + 14) * 60_000L))
    }

    @Test
    fun playTime_clockPadsMinutesAndSeconds() {
        assertEquals("04:07", PlayTime.clock(247_000))
        assertEquals("1:02:09", PlayTime.clock(3_729_000))
        assertEquals("00:00", PlayTime.clock(-5))
    }

    @Test
    fun stopwatch_accumulatesAcrossPauses() {
        val w = Stopwatch()
        w.toggle(1_000)
        assertEquals(500L, w.elapsedMs(1_500))
        w.toggle(2_000)
        assertFalse(w.running)
        assertEquals(1_000L, w.elapsedMs(9_000))
        w.toggle(10_000)
        assertEquals(1_250L, w.elapsedMs(10_250))
        w.reset()
        assertEquals(0L, w.elapsedMs(20_000))
    }
}
