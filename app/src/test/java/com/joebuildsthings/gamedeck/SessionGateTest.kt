package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.detect.GateChange
import com.joebuildsthings.gamedeck.core.detect.SessionGate
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionGateTest {

    private val own = "com.joebuildsthings.gamedeck"

    @Test
    fun aGameInFrontStartsASession() {
        val gate = SessionGate(own)
        assertEquals(GateChange.Start("com.game"), gate.onFront("com.game", isGame = true, current = null))
        assertEquals(GateChange.None, gate.onFront("com.game", isGame = true, current = "com.game"))
    }

    @Test
    fun leavingNeedsThreeTicksInARow() {
        val gate = SessionGate(own)
        assertEquals(GateChange.None, gate.onFront("com.launcher", isGame = false, current = "com.game"))
        assertEquals(GateChange.None, gate.onFront("com.launcher", isGame = false, current = "com.game"))
        assertEquals(GateChange.End, gate.onFront("com.launcher", isGame = false, current = "com.game"))
    }

    @Test
    fun returningToTheGameResetsTheCount() {
        val gate = SessionGate(own)
        gate.onFront("com.android.permissioncontroller", isGame = false, current = "com.game")
        gate.onFront("com.android.permissioncontroller", isGame = false, current = "com.game")
        gate.onFront("com.game", isGame = true, current = "com.game")
        assertEquals(GateChange.None, gate.onFront("com.launcher", isGame = false, current = "com.game"))
        assertEquals(GateChange.None, gate.onFront("com.launcher", isGame = false, current = "com.game"))
    }

    @Test
    fun systemUiAndGameDeckNeverEndASession() {
        val gate = SessionGate(own)
        repeat(10) {
            assertEquals(GateChange.None, gate.onFront("com.android.systemui", isGame = false, current = "com.game"))
            assertEquals(GateChange.None, gate.onFront(own, isGame = false, current = "com.game"))
        }
    }

    @Test
    fun anotherGameSwitchesAtOnce() {
        val gate = SessionGate(own)
        assertEquals(GateChange.Switch("com.other"), gate.onFront("com.other", isGame = true, current = "com.game"))
    }

    @Test
    fun aDismissedGameStaysIgnoredUntilTheUserLeavesIt() {
        val gate = SessionGate(own)
        gate.dismiss("com.game")
        assertEquals(GateChange.None, gate.onFront("com.game", isGame = true, current = null))
        // The shade does not count as leaving.
        assertEquals(GateChange.None, gate.onFront("com.android.systemui", isGame = false, current = null))
        assertEquals(GateChange.None, gate.onFront("com.game", isGame = true, current = null))
        assertEquals(GateChange.None, gate.onFront("com.launcher", isGame = false, current = null))
        assertEquals(GateChange.Start("com.game"), gate.onFront("com.game", isGame = true, current = null))
    }
}
