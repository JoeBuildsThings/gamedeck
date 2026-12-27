package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.sessions.SessionRecorder
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun record(i: Int, fps: Float? = 60f, coverage: Float = 1f) = SessionRecord(
        packageName = "com.game.n$i",
        label = "Game $i",
        startMs = i * 1000L,
        endMs = i * 1000L + 600_000L,
        avgTempC = 36f,
        peakTempC = 40f,
        throttledMs = 0L,
        batteryStart = 90,
        batteryEnd = 80,
        avgFps = fps,
        lowFps = fps?.minus(10f),
        temps = listOf(35f, 36f),
        fpsCoverage = coverage
    )

    @Test
    fun appendWritesAtomicallyAndLeavesNoTempFile() = runBlocking {
        val dir = tmp.root
        SessionStore.append(dir, record(1))
        SessionStore.append(dir, record(2))
        val all = SessionStore.all(dir)
        assertEquals(listOf("com.game.n2", "com.game.n1"), all.map { it.packageName })
        assertFalse(File(dir, "sessions.jsonl.tmp").exists())
        assertEquals(record(1), all.last())
    }

    @Test
    fun corruptLinesAreSkippedAndNeverSwallowTheNextRecord() = runBlocking {
        val dir = tmp.root
        SessionStore.append(dir, record(1))
        val file = File(dir, "sessions.jsonl")
        file.appendText("{\"pkg\":\"cut short\n")
        file.appendText("not json at all\n")
        // The last line was cut short by a kill, with no line break after it.
        file.appendText("{\"pkg\":\"x\",\"start\":\"so")
        assertEquals(1, SessionStore.all(dir).size)

        SessionStore.append(dir, record(2))
        assertEquals(2, SessionStore.all(dir).size)
    }

    @Test
    fun concurrentAppendsAreNotLost() = runBlocking {
        val dir = tmp.root
        (1..40).map { i -> async(Dispatchers.IO) { SessionStore.append(dir, record(i)) } }.awaitAll()
        assertEquals(40, SessionStore.all(dir).size)
    }

    @Test
    fun keepsOnlyTheNewestRecords() = runBlocking {
        val dir = tmp.root
        repeat(SessionStore.KEEP + 51) { SessionStore.append(dir, record(it)) }
        val all = SessionStore.all(dir)
        assertEquals(SessionStore.KEEP, all.size)
        assertEquals("com.game.n${SessionStore.KEEP + 50}", all.first().packageName)
    }

    @Test
    fun oldRecordsWithoutCoverageCountAsFullyMeasured() {
        val line = """{"pkg":"com.old","start":0,"end":600000,"avgT":36,"peakT":40,"fps":58}"""
        val parsed = SessionStore.fromJson(line)!!
        assertEquals(1f, parsed.fpsCoverage, 0f)
        assertEquals(58f, parsed.reportedAvgFps!!, 0f)
    }

    @Test
    fun fpsIsReportedOnlyWithEnoughCoverage() {
        assertNull(record(1, coverage = 0.1f).reportedAvgFps)
        assertEquals(60f, record(1, coverage = 0.5f).reportedAvgFps!!, 0f)
    }

    @Test
    fun recorderMeasuresFpsCoverageByTime() {
        val r = SessionRecorder("com.game", "Game", startMs = 0L)
        // 60 s with the sidebar closed (5 s samples, no FPS), then 60 s open (1 s samples).
        for (t in 5..60 step 5) r.add(t * 1000L, 36f, 90, false, null, null)
        for (t in 61..120) r.add(t * 1000L, 36f, 90, false, 60f, 50f)
        val record = r.finish(120_000L)!!
        assertEquals(0.5f, record.fpsCoverage, 0.02f)
        assertTrue(record.reportedAvgFps != null)
    }

    @Test
    fun latestKeepsTheNewestSessionOfEachGame() {
        val dir = tmp.root
        SessionStore.append(dir, record(1))
        SessionStore.append(dir, record(2))
        SessionStore.append(dir, record(1).copy(peakTempC = 44f))
        val latest = SessionStore.latest(dir)
        assertEquals(setOf("com.game.n1", "com.game.n2"), latest.keys)
        assertEquals(44f, latest.getValue("com.game.n1").peakTempC, 0f)
    }

    @Test
    fun averagesWeighEachSampleByTheTimeItStandsFor() {
        val r = SessionRecorder("com.game", "Game", startMs = 0L)
        for (t in 5..100 step 5) r.add(t * 1000L, 30f, 90, false, 30f, null)
        for (t in 101..200) r.add(t * 1000L, 40f, 90, false, 60f, null)
        val record = r.finish(200_000L)!!
        assertEquals(35f, record.avgTempC, 0.1f)
        assertEquals(45f, record.avgFps!!, 0.2f)
    }

    @Test
    fun thinningKeepsThePeak() {
        val hot = List(480) { if (it == 333) 47f else 36f }
        val thin = SessionRecorder.thin(hot, 60)
        assertEquals(60, thin.size)
        assertEquals(47f, thin.max(), 0f)
        assertEquals(listOf(1f, 2f), SessionRecorder.thin(listOf(1f, 2f), 60))
    }
}
