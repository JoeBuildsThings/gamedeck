package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.perf.FpsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FpsMathTest {

    private val frameNs = 16_666_667L

    private fun latency(frames: Int, startNs: Long = 1_000_000_000L, stepNs: Long = frameNs): String =
        "16666667\n" + (0 until frames).joinToString("\n") { i ->
            val t = startNs + i * stepNs
            "$t\t$t\t$t"
        }

    @Test
    fun pickLayer_needsTheWholePackageToken() {
        val list = """
            SurfaceView[com.game.lite/com.game.lite.Main](BLAST)#7
            SurfaceView[xcom.game/xcom.game.Main](BLAST)#8
            com.game.extra/com.game.extra.Main#9
        """.trimIndent()
        assertNull(FpsMath.pickLayer(list, "com.game"))
        assertEquals("SurfaceView[com.game.lite/com.game.lite.Main](BLAST)#7", FpsMath.pickLayer(list, "com.game.lite"))
        assertEquals("SurfaceView[xcom.game/xcom.game.Main](BLAST)#8", FpsMath.pickLayer(list, "xcom.game"))
    }

    @Test
    fun pickLayer_matchesAtLineStartAndAfterBrackets() {
        val list = """
            com.game/com.game.Main#40
            SurfaceView[com.game/com.game.Main]@0(BLAST)#41
            Background for SurfaceView[com.game/com.game.Main]#42
        """.trimIndent()
        assertEquals("SurfaceView[com.game/com.game.Main]@0(BLAST)#41", FpsMath.pickLayer(list, "com.game"))
        assertEquals("com.game/com.game.Main#40", FpsMath.pickLayer("com.game/com.game.Main#40", "com.game"))
    }

    @Test
    fun pickLayer_treatsDotsLiterally() {
        assertNull(FpsMath.pickLayer("comXgame/comXgame.Main#1", "com.game"))
    }

    @Test
    fun parseLatency_countsTheSecondBeforeNow() {
        val output = latency(120)
        val last = 1_000_000_000L + 119 * frameNs
        val reading = FpsMath.parseLatency(output, nowNs = last + 1_000_000L)
        assertNotNull(reading)
        assertEquals(60f, reading!!.fps, 1.5f)
    }

    @Test
    fun parseLatency_decaysAsSoonAsFramesStop() {
        val output = latency(120)
        val last = 1_000_000_000L + 119 * frameNs
        // Frozen for half a second: only the frames still inside the window count.
        assertEquals(30f, FpsMath.parseLatency(output, nowNs = last + 500_000_000L)!!.fps, 1.5f)
        // Frozen for over a second: nothing was presented in the window.
        val frozen = FpsMath.parseLatency(output, nowNs = last + 1_100_000_000L)!!
        assertEquals(0f, frozen.fps, 0f)
        assertEquals(0f, frozen.lowFps, 0f)
    }

    @Test
    fun parseLatency_usesTheSpanWhenTheBufferIsShorterThanASecond() {
        // 100 frames at 144 Hz cover under 0.7 s; counting them would read 100.
        val step = 6_944_444L
        val output = latency(100, stepNs = step)
        val last = 1_000_000_000L + 99 * step
        assertEquals(144f, FpsMath.parseLatency(output, nowNs = last)!!.fps, 1.5f)
    }

    @Test
    fun parseLatency_rejectsGarbage() {
        assertNull(FpsMath.parseLatency(""))
        assertNull(FpsMath.parseLatency("16666667\nnot numbers here\n1 2"))
    }
}
