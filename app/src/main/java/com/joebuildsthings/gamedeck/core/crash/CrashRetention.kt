package com.joebuildsthings.gamedeck.core.crash

/** Naming and pruning rules for the crash history files. Pure Kotlin so it can be unit tested. */
object CrashRetention {
    private const val PREFIX = "crash_"
    private const val SUFFIX = ".txt"

    fun fileName(epochMs: Long): String = "$PREFIX$epochMs$SUFFIX"

    /** The epoch in a history file name, or null when the name is not one of ours. */
    fun epochOf(name: String): Long? {
        if (!name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) return null
        val digits = name.substring(PREFIX.length, name.length - SUFFIX.length)
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        return digits.toLongOrNull()
    }

    /** The oldest history files beyond the newest [keep]. Names that are not ours are never chosen. */
    fun toDelete(names: List<String>, keep: Int): List<String> {
        val ours = names.mapNotNull { n -> epochOf(n)?.let { n to it } }
        if (ours.size <= keep) return emptyList()
        return ours.sortedByDescending { it.second }
            .drop(keep.coerceAtLeast(0))
            .map { it.first }
    }
}
