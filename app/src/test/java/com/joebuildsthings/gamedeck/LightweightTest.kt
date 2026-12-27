package com.joebuildsthings.gamedeck

import android.app.ApplicationExitInfo
import com.joebuildsthings.gamedeck.core.crash.ExitRules
import com.joebuildsthings.gamedeck.core.frames.FrameTimes
import com.joebuildsthings.gamedeck.core.tune.GameTune
import com.joebuildsthings.gamedeck.core.tune.TuneReport
import com.joebuildsthings.gamedeck.data.store.PrefsImport
import com.joebuildsthings.gamedeck.data.store.Store
import com.joebuildsthings.gamedeck.overlay.panel.PanelLayout
import com.joebuildsthings.gamedeck.overlay.panel.PanelRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class StoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun twoProcessesNeverUndoEachOther() {
        // One Store per process: neither may remember anything the other cannot see.
        val lobby = Store(tmp.root)
        val overlay = Store(tmp.root)
        assertTrue(lobby.put("auto_detect", "true"))
        assertTrue(overlay.put("handle_y", "320"))
        assertEquals("true", overlay.get("auto_detect"))
        assertEquals("320", lobby.get("handle_y"))
        assertTrue(overlay.remove("auto_detect"))
        assertNull(lobby.get("auto_detect"))
    }

    @Test
    fun writersAtTheSameMomentLeaveOneWholeValueAndNoRubbish() {
        val pool = Executors.newFixedThreadPool(4)
        val values = (0 until 40).map { "$it".repeat(200) }
        values.forEach { v -> pool.execute { Store(tmp.root).put("profile_com.game", v) } }
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertTrue(Store(tmp.root).get("profile_com.game") in values)
        assertEquals(listOf("profile_com.game"), tmp.root.list()!!.toList())
    }

    @Test
    fun keysCannotLeaveTheFolder() {
        listOf("../crash", "a/b", "", ".hidden").forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) { Store(tmp.root).put(bad, "x") }
        }
    }

    @Test
    fun oldValuesAreImportedWithTheirTypes() {
        val store = Store(tmp.root)
        val old = mapOf("auto_detect" to true, "handle_y" to 240, "library_added" to setOf("com.b", "com.a"), "profile_com.a" to "1010")
        assertTrue(PrefsImport.run(old, store))
        assertEquals("true", store.get("auto_detect"))
        assertEquals("240", store.get("handle_y"))
        assertEquals(setOf("com.a", "com.b"), PrefsImport.decodeSet(store.get("library_added")))
        assertEquals("1010", store.get("profile_com.a"))
        assertEquals(emptySet<String>(), PrefsImport.decodeSet(null))
    }
}

class LayerNameTest {

    @Test
    fun android15And16WrapTheName() {
        val list = """
            RequestedLayerState{ActivityRecord{1f2 u0 com.game.x/.Main}#90 parentId=80 z=1}
            RequestedLayerState{com.game.x/com.game.x.Main#92 parentId=90}
            RequestedLayerState{SurfaceView[com.game.x/com.game.x.Main]#93 parentId=92 z=-2}
            RequestedLayerState{SurfaceView[com.game.x/com.game.x.Main](BLAST)#94 parentId=93 !handle}
            RequestedLayerState{Background for SurfaceView[com.game.x/com.game.x.Main]#95 parentId=93 z=-3}
        """.trimIndent()
        assertEquals(
            listOf(
                "SurfaceView[com.game.x/com.game.x.Main](BLAST)#94",
                "SurfaceView[com.game.x/com.game.x.Main]#93",
                "com.game.x/com.game.x.Main#92"
            ),
            FrameTimes.pickLayers(list, "com.game.x")
        )
    }

    @Test
    fun olderNamesStayAsTheyAre() {
        assertEquals("com.game.x/com.game.x.Main#40", FrameTimes.layerName("  com.game.x/com.game.x.Main#40 "))
    }
}

class TuneTest {

    private fun report(scaling: String, fps: Int) =
        "com.game.x interventions: [Name:com.game.x Modes: {4=[Game Mode:4,Scaling:$scaling,Use Angle:false,Fps:$fps,Loading Boost Duration:-1]}]"

    @Test
    fun onlyWhatAndroidReportsCounts() {
        assertTrue(TuneReport.confirms(report("0.7", 60), GameTune(70, 60)))
        assertTrue(TuneReport.confirms(report("0.55", 0), GameTune(55, 0)))
        assertTrue(TuneReport.confirms(report("-1.0", 30), GameTune(100, 30)))
        assertFalse(TuneReport.confirms(report("0.7", 0), GameTune(70, 60)))
        assertFalse(TuneReport.confirms("No interventions found for com.game.x", GameTune(70, 60)))
        assertTrue(TuneReport.confirms("No interventions found for com.game.x", GameTune()))
    }

    @Test
    fun damagedValuesLeaveTheGameAlone() {
        assertEquals(GameTune(70, 60), GameTune.decode(GameTune(70, 60).encode()))
        listOf(null, "", "abc", "71/61", "70").forEach { assertEquals(GameTune.NO_CAP, GameTune.decode(it).frameCap) }
        assertTrue(GameTune.decode("5/999").isDefault)
    }
}

class PanelTest {

    private val boxes = listOf(PanelLayout.fps) + (0..3).map(PanelLayout::reading)

    @Test
    fun everythingFitsAndNothingOverlaps() {
        val buttons = (0 until PanelLayout.BUTTONS).map(PanelLayout::button)
        (boxes + buttons).forEach {
            assertTrue(it.left >= 0f && it.top >= 0f && it.right <= PanelLayout.WIDTH && it.bottom <= PanelLayout.HEIGHT)
        }
        val all = boxes + buttons
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = all[i]
            val b = all[j]
            val apart = a.right <= b.left + 0.01f || b.right <= a.left + 0.01f || a.bottom <= b.top + 0.01f || b.bottom <= a.top + 0.01f
            assertTrue("$i overlaps $j", apart)
        }
        // The smallest landscape phone GameDeck runs on.
        assertTrue(PanelLayout.HEIGHT <= 320f && PanelLayout.WIDTH <= 320f)
    }

    @Test
    fun buttonsAreLargeEnoughToHit() {
        (0 until PanelLayout.BUTTONS).map(PanelLayout::button).forEach {
            assertTrue(it.width >= 48f && it.height >= 48f)
        }
    }

    @Test
    fun aSteadyThirtyIsNotADrop() {
        assertFalse(PanelRules.isFpsLow(30f, List(20) { 30f }))
        assertTrue(PanelRules.isFpsLow(41f, List(20) { 60f }))
        assertTrue(PanelRules.isFpsLow(20f, emptyList()))
        assertEquals(0.5f, PanelRules.bar(30f, listOf(30f)), 0f)
        assertEquals("1.8", PanelRules.ghz(1840))
        assertEquals("2.0", PanelRules.ghz(2002))
    }
}

class ExitRulesTest {

    @Test
    fun theOverlayIsAlwaysExplained() {
        assertNotNull(ExitRules.explain(ApplicationExitInfo.REASON_LOW_MEMORY, isOverlay = true, wasInUse = false))
        assertNotNull(ExitRules.explain(ApplicationExitInfo.REASON_SIGNALED, isOverlay = true, wasInUse = true))
        assertNotNull(ExitRules.explain(ApplicationExitInfo.REASON_USER_REQUESTED, isOverlay = true, wasInUse = true))
    }

    @Test
    fun ordinaryExitsStayQuiet() {
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_LOW_MEMORY, isOverlay = false, wasInUse = false))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_EXIT_SELF, isOverlay = true, wasInUse = true))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_CRASH, isOverlay = true, wasInUse = true))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_USER_REQUESTED, isOverlay = false, wasInUse = true))
    }
}
