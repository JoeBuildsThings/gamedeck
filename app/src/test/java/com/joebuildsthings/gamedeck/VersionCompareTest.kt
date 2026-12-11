package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.update.VersionCompare
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test fun newerMinor() = assertTrue(VersionCompare.isNewer("v0.8.0", "0.7.0"))

    @Test fun newerPatch() = assertTrue(VersionCompare.isNewer("0.7.1", "0.7.0"))

    @Test fun numericNotLexical() = assertTrue(VersionCompare.isNewer("0.10.0", "0.9.0"))

    @Test fun equalIsNotNewer() = assertFalse(VersionCompare.isNewer("0.7.0", "0.7.0"))

    @Test fun olderIsNotNewer() = assertFalse(VersionCompare.isNewer("0.6.9", "0.7.0"))

    @Test fun prefixIsIgnored() {
        assertFalse(VersionCompare.isNewer("v0.7.0", "0.7.0"))
        assertFalse(VersionCompare.isNewer("V0.7.0", "v0.7.0"))
        assertTrue(VersionCompare.isNewer("V1.0.0", "0.7.0"))
    }

    @Test fun missingPartsCountAsZero() {
        assertFalse(VersionCompare.isNewer("0.7", "0.7.0"))
        assertFalse(VersionCompare.isNewer("0.7.0", "0.7"))
        assertTrue(VersionCompare.isNewer("0.7.1", "0.7"))
        assertTrue(VersionCompare.isNewer("1", "0.9.9"))
    }

    @Test fun suffixIsIgnored() {
        assertFalse(VersionCompare.isNewer("0.7.0-beta", "0.7.0"))
        assertFalse(VersionCompare.isNewer("0.7.0+build5", "0.7.0"))
        assertTrue(VersionCompare.isNewer("0.8.0-beta", "0.7.0"))
        assertTrue(VersionCompare.isNewer("0.8.0", "0.7.0-debug"))
    }

    @Test fun garbageIsNeverNewer() {
        assertFalse(VersionCompare.isNewer("", "0.7.0"))
        assertFalse(VersionCompare.isNewer("   ", "0.7.0"))
        assertFalse(VersionCompare.isNewer("latest", "0.7.0"))
        assertFalse(VersionCompare.isNewer("v", "0.7.0"))
        assertFalse(VersionCompare.isNewer("1.x.0", "0.7.0"))
        assertFalse(VersionCompare.isNewer("0.8.0", ""))
        assertFalse(VersionCompare.isNewer("0.8.0", "dev"))
        assertFalse(VersionCompare.isNewer("1..2", "0.7.0"))
    }
}
