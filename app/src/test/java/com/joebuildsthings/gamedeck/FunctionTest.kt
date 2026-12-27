package com.joebuildsthings.gamedeck

import com.joebuildsthings.gamedeck.core.frames.FrameTimes
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.screens.Function
import com.joebuildsthings.gamedeck.shell.CpuGovernor
import com.joebuildsthings.gamedeck.shell.ShellPolicy
import com.joebuildsthings.gamedeck.ui.components.BayMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CpuGovernorTest {
    @get:Rule val folder = TemporaryFolder()

    private fun group(name: String, now: String, choices: String = "schedutil performance powersave"): File =
        folder.newFolder(name).also {
            File(it, "scaling_governor").writeText("$now\n")
            File(it, "scaling_available_governors").writeText("$choices \n")
        }

    /** Stands in for Shizuku: does on ordinary files what ls, cat and tee do on the kernel's. */
    private fun cpu(folder: File) = CpuGovernor { argv, input ->
        val target = argv.getOrNull(1).orEmpty().removePrefix("/sys/devices/system/cpu/cpufreq").let { File(folder, it) }
        when (argv.first().substringAfterLast('/')) {
            "ls" -> target.list()?.joinToString("\n")
            "cat" -> target.takeIf { it.exists() }?.readText()
            "tee" -> input.also { target.writeText(it!!) }
            else -> error("Unexpected command $argv")
        }
    }

    private fun now(name: String) = File(folder.root, "$name/scaling_governor").readText().trim()

    @Test
    fun holdsEveryGroupAndPutsItBack() {
        group("policy0", "schedutil")
        group("policy4", "sugov_ext", "sugov_ext performance")
        val cpu = cpu(folder.root)
        val before = cpu.snapshot()
        assertEquals("policy0=schedutil,policy4=sugov_ext", before)
        assertEquals("schedutil", now("policy0"))
        assertTrue(cpu.holdAtTop(before))
        assertEquals("performance", now("policy0"))
        assertEquals("performance", now("policy4"))
        assertTrue(cpu.restore(before))
        assertEquals("schedutil", now("policy0"))
        assertEquals("sugov_ext", now("policy4"))
    }

    @Test
    fun leavesGroupsAloneThatCannotDoIt() {
        group("policy0", "schedutil", "schedutil powersave")
        group("policy4", "performance")
        assertEquals("", cpu(folder.root).snapshot())
        assertFalse(cpu(folder.root).holdAtTop(""))
        assertEquals("schedutil", now("policy0"))
        assertEquals("", cpu(File(folder.root, "missing")).snapshot())
    }

    @Test
    fun refusesAnythingThatIsNotAGroup() {
        group("policy0", "schedutil")
        val cpu = cpu(folder.root)
        for (bad in listOf("../policy0=performance", "policy0=perf ormance", "policy0", "policy0=a;b", "policy0=performance,x=y")) assertFalse(bad, cpu.restore(bad))
        assertEquals("schedutil", now("policy0"))
        assertTrue(cpu.restore(""))
    }
}

class FunctionTest {

    @Test
    fun onlyTwoPermissionsCanEverBeGranted() {
        val own = "com.joebuildsthings.gamedeck"
        assertEquals(listOf("/system/bin/cmd", "package", "grant", own, "android.permission.WRITE_SECURE_SETTINGS"), ShellPolicy.grant(own, "android.permission.WRITE_SECURE_SETTINGS"))
        assertThrows(IllegalArgumentException::class.java) { ShellPolicy.grant(own, "android.permission.READ_SMS") }
        assertThrows(IllegalArgumentException::class.java) { ShellPolicy.grant("a b", "android.permission.DUMP") }
        assertEquals(listOf("/system/bin/cmd", "deviceidle", "whitelist", "+$own"), ShellPolicy.liftBatteryLimits(own))
        assertEquals(listOf("/system/bin/cmd", "activity", "kill-all"), ShellPolicy.closeSpareApps())
    }

    @Test
    fun eachSwitchChangesOnlyItself() {
        for (function in Function.entries) {
            val on = function.set(GameProfile(), true)
            assertEquals(listOf(function), Function.entries.filter { it.isOn(on) })
            assertEquals(GameProfile(), function.set(on, false))
            assertEquals(on, GameProfile.decode(on.encode()))
        }
    }

    @Test
    fun frameTimesOfTheNewestFramesAreKept() {
        val start = 5_000_000_000L
        val times = (0 until 60).map { start + it * 16_666_667L }
        val reply = "16666667\n" + times.joinToString("\n") { "${it - 1}\t$it\t${it + 1}" } + "\n"
        val reading = FrameTimes.parseLatency(reply, times.last() + 1)!!
        assertEquals(36, reading.frameMs.size)
        assertTrue(reading.frameMs.all { it in 16.6f..16.7f })
        // Frozen for two seconds: nothing moves on the graph either.
        assertTrue(FrameTimes.parseLatency(reply, times.last() + 2_000_000_000L)!!.frameMs.isEmpty())
    }

    @Test
    fun lightNeverPassesWhiteAndDarknessStaysBlack() {
        val ramp = BayMath.ramp(0xFFFF4222.toInt())
        assertEquals(0xFF000000.toInt(), ramp[0])
        assertEquals(0xFFFF4222.toInt(), ramp[150])
        assertEquals(0xFF000000.toInt(), BayMath.screen(0xFF000000.toInt(), ramp[0]))
        assertEquals(0xFFFFFFFF.toInt(), BayMath.screen(0xFFFFFFFF.toInt(), ramp[255]))
    }
}
