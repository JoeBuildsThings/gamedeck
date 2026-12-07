package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.recovery.RestoreRules
import com.joebuildsthings.gamedeck.core.recovery.SettingRestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoreRulesTest {

    @Test
    fun staleOnlyWhenDirtyAndNotHeldInThisProcess() {
        assertTrue(RestoreRules.isStale(heldInProcess = false, snapshotDirty = true))
        assertFalse(RestoreRules.isStale(heldInProcess = true, snapshotDirty = true))
        assertFalse(RestoreRules.isStale(heldInProcess = false, snapshotDirty = false))
        assertFalse(RestoreRules.isStale(heldInProcess = true, snapshotDirty = false))
    }

    @Test
    fun unsetOriginalIsDeleted() {
        assertEquals(SettingRestore.Delete, RestoreRules.planSetting(null))
    }

    @Test
    fun inRangeOriginalIsPutBackCanonically() {
        assertEquals(SettingRestore.Put("90.0"), RestoreRules.planSetting("90"))
        assertEquals(SettingRestore.Put("60.0"), RestoreRules.planSetting("60.0"))
    }

    @Test
    fun originalsTheServiceWouldRefuseFallBackToThePlatformDefault() {
        assertEquals(SettingRestore.Delete, RestoreRules.planSetting("0.0"))
        assertEquals(SettingRestore.Delete, RestoreRules.planSetting("Infinity"))
        assertEquals(SettingRestore.Delete, RestoreRules.planSetting("garbage"))
        assertEquals(SettingRestore.Delete, RestoreRules.planSetting("1000"))
    }
}
