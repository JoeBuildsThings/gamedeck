package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class GameProfileTest {

    @Test
    fun roundTripsEveryCombination() {
        for (bits in 0 until 16) {
            val p = GameProfile(bits and 1 != 0, bits and 2 != 0, bits and 4 != 0, bits and 8 != 0)
            assertEquals(p, GameProfile.decode(p.encode()))
        }
    }

    @Test
    fun missingOrShortValuesTurnTheRestOff() {
        assertEquals(GameProfile(), GameProfile.decode(null))
        assertEquals(GameProfile(), GameProfile.decode(""))
        assertEquals(GameProfile(focus = true, boost = true), GameProfile.decode("11"))
    }

    @Test
    fun anythingButOneMeansOff() {
        assertEquals(GameProfile(), GameProfile.decode("true"))
        assertEquals(GameProfile(), GameProfile.decode("\u0000\u0000\u0000\u0000"))
        assertEquals(GameProfile(focus = true, reticle = true), GameProfile.decode("1x 1"))
        assertEquals(GameProfile(), GameProfile.decode("２２２２"))
    }

    @Test
    fun extraCharactersAreIgnored() {
        assertEquals(GameProfile(true, true, true, true), GameProfile.decode("1111000011"))
    }
}
