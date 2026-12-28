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

    @Test
    fun retryingAnInterruptedImportDoesNotOverwriteValuesAlreadyChanged() {
        val store = Store(tmp.root)
        assertTrue(store.put("auto_detect", "false"))
        val old = mapOf("auto_detect" to true, "handle_y" to 240)

        assertTrue(PrefsImport.run(old, store))

        assertEquals("false", store.get("auto_detect"))
        assertEquals("240", store.get("handle_y"))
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

    private val rail = (0 until PanelLayout.PAGES).map(PanelLayout::rail)
    private val tiles = (0 until PanelLayout.TILES).map(PanelLayout::tile)
    private val pages = listOf(
        tiles + listOf(PanelLayout.maxFps, PanelLayout.live, PanelLayout.bottomRow),
        listOf(PanelLayout.resolution, PanelLayout.maxFpsAlone, PanelLayout.facts),
        (0 until 6).map(PanelLayout::row),
        listOf(PanelLayout.history)
    )

    @Test
    fun everythingFitsAndNothingOverlaps() {
        for (page in pages) {
            val all = rail + PanelLayout.header + page
            for (box in all) assertTrue("$box", box.left >= 0f && box.top >= 0f && box.right <= PanelLayout.WIDTH && box.bottom <= PanelLayout.HEIGHT)
            for (a in all.indices) for (b in a + 1 until all.size) {
                val x = minOf(all[a].right, all[b].right) - maxOf(all[a].left, all[b].left)
                val y = minOf(all[a].bottom, all[b].bottom) - maxOf(all[a].top, all[b].top)
                assertFalse("${all[a]} meets ${all[b]}", x > 0.01f && y > 0.01f)
            }
        }
    }

    @Test
    fun everythingIsLargeEnoughToHit() {
        for (box in rail + tiles + PanelLayout.bottomRow + pages[2]) assertTrue("$box", box.width >= 44f && box.height >= 44f)
        // A choice is a quarter of its row.
        assertTrue(PanelLayout.maxFps.width / 4 >= 44f && PanelLayout.maxFps.height >= 44f)
    }

    @Test
    fun aLowScreenShrinksThePanel() {
        assertEquals(1f, PanelLayout.scale(360f), 0f)
        assertTrue(PanelLayout.scale(320f) * PanelLayout.HEIGHT <= 312.1f)
    }

    @Test
    fun aSteadyThirtyHasNoStutter() {
        assertFalse(PanelRules.isStutter(33.3f, 33.3f))
        assertTrue(PanelRules.isStutter(50f, 16.7f))
        assertFalse(PanelRules.isStutter(16.7f, 8.3f))
        assertEquals(16.7f, PanelRules.typical(listOf(50f, 16.7f, 16.6f)), 0f)
        assertEquals(0f, PanelRules.typical(emptyList()), 0f)
    }

    @Test
    fun numbersReadAsAPlayerExpects() {
        assertEquals(17, PanelRules.frameMs(60f))
        assertNull(PanelRules.frameMs(0f))
        assertEquals("880 x 396", PanelRules.size(1600, 720, 55))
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
    fun anUpdateIsNotACrash() {
        val stop = ApplicationExitInfo.REASON_USER_REQUESTED
        assertNull(ExitRules.explain(stop, isOverlay = true, wasInUse = true, description = "stop com.joebuildsthings.gamedeck due to installPackageLI"))
        assertNotNull(ExitRules.explain(stop, isOverlay = true, wasInUse = true, description = "fully stop com.joebuildsthings.gamedeck/0 by user request"))
    }

    @Test
    fun ordinaryExitsStayQuiet() {
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_LOW_MEMORY, isOverlay = false, wasInUse = false))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_EXIT_SELF, isOverlay = true, wasInUse = true))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_CRASH, isOverlay = true, wasInUse = true))
        assertNull(ExitRules.explain(ApplicationExitInfo.REASON_USER_REQUESTED, isOverlay = false, wasInUse = true))
    }
}
