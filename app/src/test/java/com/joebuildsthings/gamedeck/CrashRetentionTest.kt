package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.crash.CrashRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrashRetentionTest {

    private fun name(ms: Long) = "crash_$ms.txt"

    @Test fun nothingToDeleteUnderTheLimit() {
        assertEquals(emptyList<String>(), CrashRetention.toDelete(listOf(name(1), name(2)), keep = 20))
    }

    @Test fun nothingToDeleteAtTheLimit() {
        val names = (1L..20L).map { name(it) }
        assertEquals(emptyList<String>(), CrashRetention.toDelete(names, keep = 20))
    }

    @Test fun deletesTheOldestOverTheLimit() {
        val names = (1L..23L).map { name(it) }.shuffled()
        assertEquals(listOf(name(1), name(2), name(3)), CrashRetention.toDelete(names, keep = 20).sorted())
    }

    @Test fun ordersByEpochNotByText() {
        // Lexically "crash_9" sorts after "crash_10"; the epoch decides.
        val names = listOf(name(9), name(10), name(100))
        assertEquals(listOf(name(9)), CrashRetention.toDelete(names, keep = 2))
    }

    @Test fun keepZeroDeletesAll() {
        val names = listOf(name(5), name(6))
        assertEquals(setOf(name(5), name(6)), CrashRetention.toDelete(names, keep = 0).toSet())
    }

    @Test fun foreignNamesAreNeverDeleted() {
        val names = listOf("notes.txt", "crash_abc.txt", name(1), name(2), name(3))
        assertEquals(listOf(name(1)), CrashRetention.toDelete(names, keep = 2))
    }

    @Test fun epochParsing() {
        assertEquals(1733900000123L, CrashRetention.epochOf("crash_1733900000123.txt"))
        assertNull(CrashRetention.epochOf("crash_.txt"))
        assertNull(CrashRetention.epochOf("last_crash.txt"))
        assertNull(CrashRetention.epochOf("crash_12.log"))
    }

    @Test fun fileNameRoundTrips() {
        assertEquals("crash_42.txt", CrashRetention.fileName(42L))
        assertEquals(42L, CrashRetention.epochOf(CrashRetention.fileName(42L)))
    }
}
