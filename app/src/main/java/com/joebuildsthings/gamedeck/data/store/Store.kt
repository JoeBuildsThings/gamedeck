package com.joebuildsthings.gamedeck.data.store

import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Small values shared by GameDeck's two processes, the lobby and the overlay.
 *
 * SharedPreferences keeps a private copy in every process and writes the whole file back, so two
 * processes silently undo each other. Here each key is its own small file, replaced in one step and
 * never cached: both sides always read the newest value, and a write can only touch its own key.
 */
class Store(private val dir: File) {

    /** Null when the key is unset or unreadable. */
    fun get(key: String): String? = try {
        fileOf(key).takeIf { it.isFile }?.readText()
    } catch (_: IOException) {
        // The other process removed it between the check and the read.
        null
    }

    /** True once the value is on disk. */
    fun put(key: String, value: String): Boolean {
        val target = fileOf(key)
        val tmp = File(dir, "$key.${UUID.randomUUID()}$TMP")
        return try {
            dir.mkdirs()
            FileOutputStream(tmp).use { out ->
                out.write(value.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (e: IOException) {
            Log.e(TAG, "Saving $key failed", e)
            tmp.delete()
            false
        }
    }

    /** True once the key is gone. */
    fun remove(key: String): Boolean = try {
        Files.deleteIfExists(fileOf(key).toPath())
        true
    } catch (e: IOException) {
        Log.e(TAG, "Removing $key failed", e)
        false
    }

    private fun fileOf(key: String): File {
        require(KEY.matches(key)) { "Key is not valid" }
        return File(dir, key)
    }

    private companion object {
        const val TAG = "GameDeckStore"
        const val TMP = ".tmp"
        val KEY = Regex("[A-Za-z0-9_][A-Za-z0-9_.]*")
    }
}

/** Copies the values an older version kept in SharedPreferences. Pure apart from [store]. */
object PrefsImport {
    /** True when every value landed; a failed import runs again at the next start. */
    fun run(old: Map<String, *>, store: Store): Boolean = old.all { (key, value) ->
        if (store.get(key) != null) {
            true
        } else {
            when (value) {
                null -> true
                is Set<*> -> store.put(key, encodeSet(value.filterIsInstance<String>().toSet()))
                else -> store.put(key, value.toString())
            }
        }
    }

    fun encodeSet(values: Set<String>): String = values.sorted().joinToString("\n")

    fun decodeSet(raw: String?): Set<String> = raw.orEmpty().split('\n').filter { it.isNotBlank() }.toSet()
}
