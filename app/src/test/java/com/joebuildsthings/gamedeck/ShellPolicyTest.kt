package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.shell.RemoteCommand
import com.joebuildsthings.gamedeck.shell.ShellPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            listOf(ShellPolicy.CMD, "settings", "delete", "system", "peak_refresh_rate"),
            ShellPolicy.deleteSetting("peak_refresh_rate")
        )
        rejects { ShellPolicy.deleteSetting("screen_brightness") }
        rejects { ShellPolicy.deleteSetting("min_refresh_rate ") }
        rejects { ShellPolicy.deleteSetting("adb_enabled") }
        rejects { ShellPolicy.deleteSetting(null) }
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
    fun setGame_leavesOutWhateverStaysAtItsDefault() {
        val head = listOf(ShellPolicy.CMD, "game", "set")
        assertEquals(head + listOf("--downscale", "0.7", "--fps", "60", "com.game.x"), ShellPolicy.setGame("com.game.x", 70, 60))
        assertEquals(head + listOf("--downscale", "0.55", "com.game.x"), ShellPolicy.setGame("com.game.x", 55, 0))
        assertEquals(head + listOf("--fps", "30", "com.game.x"), ShellPolicy.setGame("com.game.x", 100, 30))
        rejects { ShellPolicy.setGame("com.game.x", 100, 0) }
        rejects { ShellPolicy.setGame("com.game.x", 10, 0) }
        rejects { ShellPolicy.setGame("com.game.x", 70, 144) }
        rejects { ShellPolicy.setGame("com.game.x; id", 70, 60) }
    }

    @Test
    fun grant_isAlwaysTheOnePermission() {
        assertEquals(
            listOf(ShellPolicy.CMD, "package", "grant", "com.joebuildsthings.gamedeck", "android.permission.DUMP"),
            ShellPolicy.grant("com.joebuildsthings.gamedeck", "android.permission.DUMP")
        )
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
    fun fixedCommandsNeverUseAShell() {
        val all = listOf(
            ShellPolicy.resetGame("com.game.x"),
            ShellPolicy.standardGameMode("com.game.x"),
            ShellPolicy.readGame("com.game.x"),
            ShellPolicy.setGame("com.game.x", 70, 60),
            ShellPolicy.deleteSetting("min_refresh_rate")
        )
        all.forEach { argv ->
            assertEquals(ShellPolicy.CMD, argv.first())
            assertFalse(argv.any { it == "sh" || it == "-c" })
        }
    }

    @Test
    fun readCapped_keepsTheHeadAndDrainsTheRest() {
        val data = ByteArray(10_000) { (it % 251).toByte() }
        val stream = ByteArrayInputStream(data)
        assertArrayEquals(data.copyOf(4_096), RemoteCommand.readCapped(stream, 4_096))
        assertEquals(0, stream.available())
        assertArrayEquals(data, RemoteCommand.readCapped(ByteArrayInputStream(data), ShellPolicy.MAX_OUTPUT_BYTES))
    }

    @Test
    fun readCapped_keepsWhatCameBeforeTheCommandWasStopped() {
        val broken = object : java.io.InputStream() {
            private var sent = false
            override fun read(): Int = throw java.io.IOException("closed")
            override fun read(b: ByteArray): Int {
                if (sent) throw java.io.IOException("closed")
                sent = true
                b[0] = 'x'.code.toByte()
                return 1
            }
        }
        assertEquals("x", String(RemoteCommand.readCapped(broken, 100)))
    }

    @Test
    fun cpuFiles_areOnlyTheGovernorOfARealGroup() {
        assertEquals(listOf("/system/bin/tee", "/sys/devices/system/cpu/cpufreq/policy4/scaling_governor"), ShellPolicy.writeCpu("policy4", "scaling_governor"))
        rejects { ShellPolicy.writeCpu("policy0/../..", "scaling_governor") }
        rejects { ShellPolicy.writeCpu("policy0", "scaling_max_freq") }
        rejects { ShellPolicy.readCpu("cpu0", "scaling_governor") }
    }
}
