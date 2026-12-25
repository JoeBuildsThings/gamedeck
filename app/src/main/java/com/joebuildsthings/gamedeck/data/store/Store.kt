package com.joebuildsthings.gamedeck.data.store

import java.io.File

/**
 * Small values shared by GameDeck's two processes, the lobby and the overlay.
 *
 * SharedPreferences keeps a private copy in every process and writes the whole file back, so two
 * processes silently undo each other. Here each key is its own small file, replaced in one step and
 * never cached: both sides always read the newest value, and a write can only touch its own key.
 */
class Store(private val dir: File) {

    /** Null when the key is unset or unreadable. */
    fun get(key: String): String? = File(dir, key).takeIf { it.isFile }?.readText()

    /** True once the value is on disk. */
    fun put(key: String, value: String): Boolean {
        dir.mkdirs()
        val tmp = File(dir, "$key.tmp")
        tmp.writeText(value)
        return tmp.renameTo(File(dir, key))
    }

    /** True once the key is gone. */
    fun remove(key: String): Boolean = File(dir, key).let { !it.exists() || it.delete() }
}
