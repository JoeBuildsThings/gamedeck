package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.detect.GateChange
import com.joebuildsthings.gamedeck.core.detect.SessionGate
import com.joebuildsthings.gamedeck.core.detect.WatchPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionGateTest {

    private val own = "com.joebuildsthings.gamedeck"
    private val gate = SessionGate()

    private fun game(name: String, current: String?, at: Long) = gate.onFront(name, isGame = true, current = current, nowMs = at)
    private fun other(name: String, current: String?, at: Long) = gate.onFront(name, isGame = false, current = current, nowMs = at)

    @Test
    fun aGameInFrontStartsASession() {
        assertEquals(GateChange.Start("com.game"), game("com.game", null, 0))
        assertEquals(GateChange.None, game("com.game", "com.game", 1_000))
    }

    @Test
    fun leavingNeedsThreeSecondsHoweverOftenWeLook() {
        assertEquals(GateChange.None, other("com.launcher", "com.game", 10_000))
        assertTrue(gate.isUnsure)
        assertEquals(GateChange.None, other("com.launcher", "com.game", 10_100))
        assertEquals(GateChange.None, other("com.launcher", "com.game", 12_900))
        assertEquals(GateChange.End, other("com.launcher", "com.game", 13_000))
        assertFalse(gate.isUnsure)
    }

    @Test
    fun returningToTheGameStartsTheCountOver() {
        other("com.android.permissioncontroller", "com.game", 0)
        game("com.game", "com.game", 2_000)
        assertFalse(gate.isUnsure)
        assertEquals(GateChange.None, other("com.launcher", "com.game", 4_000))
        assertEquals(GateChange.None, other("com.launcher", "com.game", 6_000))
    }

    @Test
    fun systemUiNeverEndsASession() {
        for (t in 0L..60_000L step 5_000L) assertEquals(GateChange.None, other("com.android.systemui", "com.game", t))
    }

    @Test
    fun goingBackToGameDeckEndsTheSession() {
        assertEquals(GateChange.None, other(own, "com.game", 0))
        assertEquals(GateChange.End, other(own, "com.game", 3_000))
    }

    @Test
    fun anotherGameSwitchesAtOnce() {
        assertEquals(GateChange.Switch("com.other"), game("com.other", "com.game", 0))
    }

    @Test
    fun aDismissedGameStaysIgnoredUntilThePlayerLeavesIt() {
        gate.dismiss("com.game")
        assertEquals(GateChange.None, game("com.game", null, 0))
        // The shade does not count as leaving.
        assertEquals(GateChange.None, other("com.android.systemui", null, 1_000))
        assertEquals(GateChange.None, game("com.game", null, 2_000))
        assertEquals(GateChange.None, other("com.launcher", null, 3_000))
        assertEquals(GateChange.Start("com.game"), game("com.game", null, 4_000))
    }

    @Test
    fun paceIsSlowUnlessSomethingIsAboutToChange() {
        assertEquals(WatchPace.IDLE_MS, WatchPace.next(inGame = false, unsure = false, sinceLaunchMs = null))
        assertEquals(WatchPace.IN_GAME_MS, WatchPace.next(inGame = true, unsure = false, sinceLaunchMs = null))
        assertEquals(WatchPace.UNSURE_MS, WatchPace.next(inGame = true, unsure = true, sinceLaunchMs = null))
        assertEquals(WatchPace.LAUNCHING_MS, WatchPace.next(inGame = false, unsure = false, sinceLaunchMs = 4_000))
        assertEquals(WatchPace.IDLE_MS, WatchPace.next(inGame = false, unsure = false, sinceLaunchMs = 11_000))
    }
}
