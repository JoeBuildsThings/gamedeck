package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.shell.ProcessRunner
import com.joebuildsthings.gamedeck.shell.ShellPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class ShellPolicyTest {

    private fun rejects(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { block() }
    }

    @Test
    fun settingKeys_onlyRefreshRatesAreAllowed() {
        assertEquals(
            listOf(ShellPolicy.CMD, "settings", "get", "system", "peak_refresh_rate"),
            ShellPolicy.getSetting("peak_refresh_rate")
        )
        rejects { ShellPolicy.getSetting("screen_brightness") }
        rejects { ShellPolicy.getSetting("min_refresh_rate ") }
        rejects { ShellPolicy.deleteSetting("adb_enabled") }
        rejects { ShellPolicy.getSetting(null) }
    }

    @Test
    fun rates_areBoundedFiniteAndCanonical() {
        assertEquals("120.0", ShellPolicy.requireRate("120"))
        assertEquals("30.0", ShellPolicy.requireRate("30.0"))
        assertEquals("240.0", ShellPolicy.requireRate(" 240 "))
        rejects { ShellPolicy.requireRate("29.9") }
        rejects { ShellPolicy.requireRate("240.1") }
        rejects { ShellPolicy.requireRate("0.0") }
        rejects { ShellPolicy.requireRate("NaN") }
        rejects { ShellPolicy.requireRate("Infinity") }
        rejects { ShellPolicy.requireRate("120; reboot") }
        rejects { ShellPolicy.requireRate("") }
        rejects { ShellPolicy.requireRate(null) }
    }

    @Test
    fun putSetting_carriesTheValueAsItsOwnArgument() {
        assertEquals(
            listOf(ShellPolicy.CMD, "settings", "put", "system", "min_refresh_rate", "90.0"),
            ShellPolicy.putSetting("min_refresh_rate", "90")
        )
        rejects { ShellPolicy.putSetting("min_refresh_rate", "90 && rm -rf /") }
    }

    @Test
    fun gameModes_onlyPerformanceAndStandard() {
        assertEquals(
            listOf(ShellPolicy.CMD, "game", "mode", "performance", "com.game.x"),
            ShellPolicy.gameMode("performance", "com.game.x")
        )
        rejects { ShellPolicy.gameMode("battery", "com.game.x") }
        rejects { ShellPolicy.gameMode("Performance", "com.game.x") }
    }

    @Test
    fun packages_rejectInjectionAndMalformedNames() {
        assertEquals("com.example.my_game2", ShellPolicy.requirePackage("com.example.my_game2"))
        listOf(
            "com.game;reboot",
            "com.game && id",
            "com.game|sh",
            "\$(id).x",
            "`id`.x",
            "com.game\nx",
            "com.game x",
            "--user.x",
            "com.game-x",
            "comgame",
            ".com.game",
            "com..game",
            "com.game.",
            "1com.game",
            "com.gáme",
            "",
            "a." + "b".repeat(300)
        ).forEach { bad -> rejects { ShellPolicy.requirePackage(bad) } }
        rejects { ShellPolicy.requirePackage(null) }
    }

    @Test
    fun layers_keepRealNamesButRejectControlCharacters() {
        val real = "SurfaceView[com.game.x/com.game.x.MainActivity](BLAST)#41"
        assertEquals(
            listOf(ShellPolicy.DUMPSYS, "SurfaceFlinger", "--latency", real),
            ShellPolicy.layerLatency(real)
        )
        // Shell metacharacters are inert: the name is one argv entry, never parsed.
        assertEquals("a'b \$(id) ; c", ShellPolicy.requireLayer("a'b \$(id) ; c"))
        rejects { ShellPolicy.requireLayer("layer\u0000--list") }
        rejects { ShellPolicy.requireLayer("layer\nnext") }
        rejects { ShellPolicy.requireLayer("layer\u007f") }
        rejects { ShellPolicy.requireLayer("") }
        rejects { ShellPolicy.requireLayer("x".repeat(513)) }
    }

    @Test
    fun fixedCommandsNeverUseAShell() {
        val all = listOf(
            ShellPolicy.killCachedApps(),
            ShellPolicy.listLayers(),
            ShellPolicy.getSetting("min_refresh_rate"),
            ShellPolicy.gameMode("standard", "com.game.x")
        )
        all.forEach { argv ->
            assertTrue(argv.first() == ShellPolicy.CMD || argv.first() == ShellPolicy.DUMPSYS)
            assertFalse(argv.any { it == "sh" || it == "-c" })
        }
    }

    @Test
    fun parseSetting_treatsTheWordNullAsUnset() {
        assertNull(ShellPolicy.parseSetting("null\n"))
        assertNull(ShellPolicy.parseSetting(""))
        assertEquals("90.0", ShellPolicy.parseSetting("90.0\n"))
    }

    @Test
    fun readCapped_keepsTheHeadAndDrainsTheRest() {
        val data = ByteArray(10_000) { (it % 251).toByte() }
        val capped = ProcessRunner.readCapped(ByteArrayInputStream(data), 4_096)
        assertTrue(capped.truncated)
        assertArrayEquals(data.copyOf(4_096), capped.bytes)

        val whole = ProcessRunner.readCapped(ByteArrayInputStream(data), ShellPolicy.MAX_OUTPUT_BYTES)
        assertFalse(whole.truncated)
        assertEquals(10_000, whole.bytes.size)
    }

    @Test
    fun outputCap_staysFarBelowTheBinderLimit() {
        assertTrue(ShellPolicy.MAX_OUTPUT_BYTES * 2 < 1024 * 1024)
    }
}
