package com.joebuildsthings.gamedeck.shell

import java.io.File
import java.io.IOException

/**
 * Holds every CPU core group at its highest clock by choosing the kernel's own "performance"
 * governor. The files belong to root, so this can only work on a rooted phone. It is not an
 * overclock: the kernel's own maximum stays the maximum, and heat protection stays on.
 * [root] is a parameter so the rules can be unit tested on ordinary files.
 */
class CpuGovernor(private val root: File = File("/sys/devices/system/cpu/cpufreq")) {

    /** The groups that really changed, as "policy0=schedutil,policy4=schedutil", or an empty string. */
    fun holdAtTop(): String = groups().mapNotNull { group ->
        val governor = File(group, GOVERNOR)
        val before = read(governor) ?: return@mapNotNull null
        val choices = read(File(group, "scaling_available_governors")).orEmpty().split(' ')
        if (before == TOP || TOP !in choices) return@mapNotNull null
        if (write(governor, TOP)) "${group.name}=$before" else null
    }.joinToString(",")

    /** True when every group named in [before] is back. Anything malformed is refused. */
    fun restore(before: String): Boolean {
        if (before.isEmpty()) return true
        val entries = before.split(',').map { ENTRY.matchEntire(it) ?: return false }
        return entries.map { write(File(File(root, it.groupValues[1]), GOVERNOR), it.groupValues[2]) }.all { it }
    }

    private fun groups(): List<File> =
        root.listFiles { file -> GROUP.matches(file.name) }.orEmpty().sortedBy { it.name }

    private fun read(file: File): String? = try {
        file.readText().trim().ifEmpty { null }
    } catch (_: IOException) {
        null
    }

    /** The kernel may accept a write and ignore it, so the file is read back. */
    private fun write(file: File, value: String): Boolean = try {
        if (!file.exists()) false else {
            file.writeText(value)
            read(file) == value
        }
    } catch (_: IOException) {
        false
    }

    private companion object {
        const val GOVERNOR = "scaling_governor"
        const val TOP = "performance"
        val GROUP = Regex("policy[0-9]{1,2}")
        val ENTRY = Regex("(policy[0-9]{1,2})=([a-z0-9_]{1,24})")
    }
}
