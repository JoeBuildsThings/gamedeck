package com.joebuildsthings.gamedeck.shell

/**
 * Holds every CPU core group at its highest clock by choosing the kernel's own "performance"
 * governor. The files belong to root, so this can only work on a rooted phone. It is not an
 * overclock: the kernel's own maximum stays the maximum, and heat protection stays on.
 * [run] takes a command and its input, and returns what it printed or null when it failed.
 */
class CpuGovernor(private val run: (List<String>, String?) -> String?) {

    /** What every group that could go to the top uses now, as "policy0=schedutil,policy4=schedutil". */
    fun snapshot(): String = groups().mapNotNull { group ->
        val now = read(group, GOVERNOR) ?: return@mapNotNull null
        val choices = read(group, "scaling_available_governors").orEmpty().split(' ')
        if (now == TOP || TOP !in choices) null else "$group=$now"
    }.joinToString(",")

    /** True when at least one group named in [snapshot] now runs at its top clock. */
    fun holdAtTop(snapshot: String): Boolean =
        entries(snapshot).orEmpty().map { (group, _) -> write(group, TOP) }.any { it }

    /** True when every group named in [snapshot] is back. Anything malformed is refused. */
    fun restore(snapshot: String): Boolean =
        entries(snapshot)?.map { (group, before) -> write(group, before) }?.all { it } == true

    private fun entries(snapshot: String): List<Pair<String, String>>? {
        if (snapshot.isEmpty()) return emptyList()
        return snapshot.split(',').map {
            val match = ENTRY.matchEntire(it) ?: return null
            match.groupValues[1] to match.groupValues[2]
        }
    }

    private fun groups(): List<String> =
        run(ShellPolicy.listCpuGroups(), null).orEmpty().lines().map { it.trim() }.filter(ShellPolicy.CPU_GROUP::matches).sorted()

    private fun read(group: String, file: String): String? =
        run(ShellPolicy.readCpu(group, file), null)?.trim()?.ifEmpty { null }

    /** The kernel may accept a write and ignore it, so the file is read back. */
    private fun write(group: String, value: String): Boolean =
        run(ShellPolicy.writeCpu(group, GOVERNOR), value) != null && read(group, GOVERNOR) == value

    private companion object {
        const val GOVERNOR = ShellPolicy.CPU_GOVERNOR
        const val TOP = "performance"
        val ENTRY = Regex("(policy[0-9]{1,2})=([a-z0-9_]{1,24})")
    }
}
