package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.frames.FrameTimes
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.sessions.SessionRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PerfLogicTest {

    private fun pickFirst(list: String, pkg: String) = FrameTimes.pickLayers(list, pkg).firstOrNull()

    @Test
    fun pickLayer_prefersTheGamesSurfaceView() {
        val list = """
            com.android.systemui/NavigationBar0#12
            com.game.x/com.game.x.MainActivity#40
            SurfaceView[com.game.x/com.game.x.MainActivity](BLAST)#41
            Background for SurfaceView[com.game.x/com.game.x.MainActivity]#42
        """.trimIndent()
        assertEquals("SurfaceView[com.game.x/com.game.x.MainActivity](BLAST)#41", pickFirst(list, "com.game.x"))
        assertNull(pickFirst(list, "com.other"))
    }

    @Test
    fun parseLatency_countsFramesPresentedInTheLastSecond() {
        val frameNs = 16_666_667L
        val rows = (0 until 120).joinToString("\n") { i ->
            val t = 1_000_000_000L + i * frameNs
            "$t\t$t\t$t"
        }
        val reading = FrameTimes.parseLatency("16666667\n$rows")
        assertNotNull(reading)
        assertEquals(60f, reading!!.fps, 1.5f)
        assertEquals(60f, reading.lowFps, 1.5f)
    }

    @Test
    fun parseLatency_ignoresPendingFramesAndShortOutput() {
        assertNull(FrameTimes.parseLatency("16666667\n0\t0\t0"))
        val pending = "16666667\n1\t9223372036854775807\t1\n2\t9223372036854775807\t2"
        assertNull(FrameTimes.parseLatency(pending))
    }

    @Test
    fun parseLatency_reportsZeroWhenTheGameStoppedDrawing() {
        val rows = (0 until 10).joinToString("\n") { i -> val t = 1_000_000_000L + i * 16_666_667L; "$t\t$t\t$t" }
        val reading = FrameTimes.parseLatency("16666667\n$rows", nowNs = 10_000_000_000L)
        assertEquals(0f, reading!!.fps, 0f)
    }

    @Test
    fun profile_roundTripsThroughItsCompactForm() {
        val p = GameProfile(focus = true, brightnessLock = true, reticle = false)
        assertEquals("1010", p.encode())
        assertEquals(p, GameProfile.decode("1010"))
        assertEquals(GameProfile(), GameProfile.decode(null))
    }

    @Test
    fun recorder_summarisesASession() {
        val r = SessionRecorder("com.game.x", "Game", startMs = 0L)
        for (s in 0..120) {
            r.add(nowMs = s * 1000L, tempC = if (s < 60) 36f else 42f, battery = 80 - s / 60, throttling = s > 100, fps = 60f, lowFps = 50f)
        }
        val record = r.finish(endMs = 120_000L)!!
        assertEquals(42f, record.peakTempC, 0f)
        assertEquals(39f, record.avgTempC, 0.2f)
        assertEquals(20_000L, record.throttledMs)
        assertEquals(60f, record.avgFps!!, 0f)
        assertEquals(60f, record.drainPerHour!!, 0.5f)
        assertNull(SessionRecorder("x", "x", 0L).finish(10_000L))
    }
}
