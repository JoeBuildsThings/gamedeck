package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class GameProfileTest {

    @Test
    fun everyCombinationRoundTrips() {
        val flags = listOf(true, false)
        for (f in flags) for (b in flags) for (r in flags) {
            val profile = GameProfile(focus = f, brightnessLock = b, reticle = r)
            assertEquals(profile, GameProfile.decode(profile.encode()))
        }
    }

    @Test
    fun profilesSavedWithBoostKeepTheirOtherTools() {
        assertEquals(GameProfile(focus = true, boost = true, reticle = true), GameProfile.decode("1101"))
        assertEquals(GameProfile(boost = true), GameProfile.decode("0100"))
    }

    @Test
    fun shortOrMissingValuesFallBackToOff() {
        assertEquals(GameProfile(), GameProfile.decode(""))
        assertEquals(GameProfile(focus = true), GameProfile.decode("1"))
    }
}
