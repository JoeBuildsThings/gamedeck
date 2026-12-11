package com.joebuildsthings.gamedeck.core.update

/** Compares release tags such as "v0.8.0" against the installed version name. */
object VersionCompare {

    /** True only when [remoteTag] is strictly newer than [current]. Unreadable input is never newer. */
    fun isNewer(remoteTag: String, current: String): Boolean {
        val remote = parse(remoteTag) ?: return false
        val local = parse(current) ?: return false
        val size = maxOf(remote.size, local.size)
        for (i in 0 until size) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parse(raw: String): List<Int>? {
        var text = raw.trim()
        if (text.startsWith("v") || text.startsWith("V")) text = text.substring(1)
        val end = text.indexOfFirst { it == '-' || it == '+' }
        if (end >= 0) text = text.substring(0, end)
        if (text.isEmpty()) return null
        val parts = text.split(".")
        val numbers = ArrayList<Int>(parts.size)
        for (part in parts) {
            if (part.isEmpty() || !part.all { it in '0'..'9' }) return null
            numbers.add(part.toIntOrNull() ?: return null)
        }
        return numbers
    }
}
