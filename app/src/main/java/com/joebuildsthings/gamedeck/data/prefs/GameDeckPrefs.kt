package com.joebuildsthings.gamedeck.data.prefs

import android.content.Context
import com.joebuildsthings.gamedeck.core.recovery.RefreshOriginal
import com.joebuildsthings.gamedeck.data.store.PrefsImport
import com.joebuildsthings.gamedeck.data.store.Store
import java.io.File
import java.io.RandomAccessFile

object GameDeckPrefs {

    private const val PREFS_NAME = "gamedeck_prefs"
    private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
    private const val KEY_AUTO_DETECT = "auto_detect"
    private const val KEY_AUTO_DETECT_USER_OFF = "auto_detect_user_off"
    private const val KEY_ADDED = "library_added"
    private const val KEY_HIDDEN = "library_hidden"
    private const val KEY_HANDLE_Y = "handle_y"
    private const val KEY_HANDLE_LEFT = "handle_left"
    private const val KEY_PROFILE_PREFIX = "profile_"
    private const val KEY_TUNE_PREFIX = "tune_"
    private const val KEY_LAST_EXIT_SEEN = "last_exit_seen"
    private const val KEY_LAST_GAME = "last_game"
    private const val KEY_LAST_SUMMARY = "last_summary"

    // Restore snapshot: the user's original values, written before a tool changes them.
    private const val KEY_RESTORE_DND = "restore_dnd"
    private const val KEY_RESTORE_BRIGHTNESS = "restore_brightness"
    private const val KEY_RESTORE_SAVER = "restore_saver"
    private const val KEY_RESTORE_CPU = "restore_cpu"
    private const val KEY_RESTORE_REFRESH = "restore_refresh"
    private const val KEY_RESTORE_MIN_RATE = "restore_min_rate"
    private const val KEY_RESTORE_PEAK_RATE = "restore_peak_rate"
    private const val KEY_RESTORE_GAME_PACKAGE = "restore_game_package"

    const val DEFAULT_HANDLE_Y = 240

    private const val DIR = "state"
    private const val IMPORTED = "imported"
    private const val LOCK_FILE = "state.lock"

    @Volatile private var ready: Store? = null

    /** The shared store. Values from versions that used SharedPreferences are imported once. */
    private fun store(context: Context): Store = ready ?: synchronized(this) {
        ready ?: open(context.applicationContext).also { ready = it }
    }

    private fun open(context: Context): Store {
        val store = Store(File(context.filesDir, DIR))
        if (store.get(IMPORTED) != null) return store
        // Both processes may start at once after an update; the lock lets one import and one wait.
        RandomAccessFile(File(context.filesDir, LOCK_FILE), "rw").use { file ->
            file.channel.lock().use {
                if (store.get(IMPORTED) == null) {
                    val old = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    if (PrefsImport.run(old.all, store) && store.put(IMPORTED, "1")) {
                        context.deleteSharedPreferences(PREFS_NAME)
                    }
                }
            }
        }
        return store
    }

    private fun flag(context: Context, key: String): Boolean = store(context).get(key) == "true"

    fun wasNotificationPermissionAsked(context: Context): Boolean =
        flag(context, KEY_NOTIFICATIONS_ASKED)

    fun markNotificationPermissionAsked(context: Context) {
        store(context).put(KEY_NOTIFICATIONS_ASKED, true.toString())
    }

    fun isAutoDetect(context: Context): Boolean = flag(context, KEY_AUTO_DETECT)

    fun setAutoDetect(context: Context, enabled: Boolean) {
        store(context).put(KEY_AUTO_DETECT, enabled.toString())
    }

    /** True only when the user switched detection off themselves; otherwise it turns on by itself. */
    fun isAutoDetectUserOff(context: Context): Boolean = flag(context, KEY_AUTO_DETECT_USER_OFF)

    fun setAutoDetectUserOff(context: Context, off: Boolean) {
        store(context).put(KEY_AUTO_DETECT_USER_OFF, off.toString())
    }

    /** Apps the user added by hand. */
    fun addedPackages(context: Context): Set<String> =
        PrefsImport.decodeSet(store(context).get(KEY_ADDED))

    /** Detected games the user removed from the lobby. */
    fun hiddenPackages(context: Context): Set<String> =
        PrefsImport.decodeSet(store(context).get(KEY_HIDDEN))

    fun saveLibrary(context: Context, added: Set<String>, hidden: Set<String>) {
        store(context).put(KEY_ADDED, PrefsImport.encodeSet(added))
        store(context).put(KEY_HIDDEN, PrefsImport.encodeSet(hidden))
    }

    fun handleY(context: Context): Int = store(context).get(KEY_HANDLE_Y)?.toIntOrNull() ?: DEFAULT_HANDLE_Y

    fun saveHandleY(context: Context, y: Int) {
        store(context).put(KEY_HANDLE_Y, y.toString())
    }

    fun isHandleLeft(context: Context): Boolean = flag(context, KEY_HANDLE_LEFT)

    fun setHandleLeft(context: Context, left: Boolean) {
        store(context).put(KEY_HANDLE_LEFT, left.toString())
    }

    fun gameProfile(context: Context, packageName: String): String? =
        store(context).get(KEY_PROFILE_PREFIX + packageName)

    fun saveGameProfile(context: Context, packageName: String, encoded: String) {
        store(context).put(KEY_PROFILE_PREFIX + packageName, encoded)
    }

    /** The resolution and frame cap the player last applied to a game, as GameTune stores it. */
    fun gameTune(context: Context, packageName: String): String? =
        store(context).get(KEY_TUNE_PREFIX + packageName)

    fun saveGameTune(context: Context, packageName: String, encoded: String) {
        store(context).put(KEY_TUNE_PREFIX + packageName, encoded)
    }

    /** Time of the newest process exit already shown in the logs. */
    fun lastExitSeen(context: Context): Long = store(context).get(KEY_LAST_EXIT_SEEN)?.toLongOrNull() ?: 0L

    fun saveLastExitSeen(context: Context, timeMs: Long) {
        store(context).put(KEY_LAST_EXIT_SEEN, timeMs.toString())
    }

    fun lastGame(context: Context): String? = store(context).get(KEY_LAST_GAME)

    fun lastSummary(context: Context): String? = store(context).get(KEY_LAST_SUMMARY)

    fun saveLastGame(context: Context, packageName: String, summary: String?) {
        store(context).put(KEY_LAST_GAME, packageName)
        if (summary != null) store(context).put(KEY_LAST_SUMMARY, summary) else store(context).remove(KEY_LAST_SUMMARY)
    }

    // region restore snapshot
    // The original must be on disk before the system setting changes, or a process kill in
    // between would lose it. Each writer returns false when the write failed, and callers then
    // leave the system setting alone.

    fun restoreDnd(context: Context): Int? = store(context).get(KEY_RESTORE_DND)?.toIntOrNull()

    fun saveRestoreDnd(context: Context, filter: Int): Boolean =
        store(context).put(KEY_RESTORE_DND, filter.toString())

    fun clearRestoreDnd(context: Context): Boolean = store(context).remove(KEY_RESTORE_DND)

    fun restoreBrightness(context: Context): Int? = store(context).get(KEY_RESTORE_BRIGHTNESS)?.toIntOrNull()

    fun saveRestoreBrightness(context: Context, mode: Int): Boolean =
        store(context).put(KEY_RESTORE_BRIGHTNESS, mode.toString())

    fun clearRestoreBrightness(context: Context): Boolean =
        store(context).remove(KEY_RESTORE_BRIGHTNESS)

    /** True when battery saver was on before GameDeck held it off. */
    fun restoreBatterySaver(context: Context): Boolean = flag(context, KEY_RESTORE_SAVER)

    fun saveRestoreBatterySaver(context: Context): Boolean = store(context).put(KEY_RESTORE_SAVER, true.toString())

    fun clearRestoreBatterySaver(context: Context): Boolean = store(context).remove(KEY_RESTORE_SAVER)

    /** What the CPU core groups used before a boost on a rooted phone. */
    fun restoreCpu(context: Context): String? = store(context).get(KEY_RESTORE_CPU)

    fun saveRestoreCpu(context: Context, before: String): Boolean = store(context).put(KEY_RESTORE_CPU, before)

    fun clearRestoreCpu(context: Context): Boolean = store(context).remove(KEY_RESTORE_CPU)

    /** Left by versions that forced the refresh rate. Read and cleared, never written again. */
    fun restoreRefresh(context: Context): RefreshOriginal? {
        if (!flag(context, KEY_RESTORE_REFRESH)) return null
        return RefreshOriginal(store(context).get(KEY_RESTORE_MIN_RATE), store(context).get(KEY_RESTORE_PEAK_RATE))
    }

    fun clearRestoreRefresh(context: Context): Boolean =
        store(context).remove(KEY_RESTORE_REFRESH) and
            store(context).remove(KEY_RESTORE_MIN_RATE) and
            store(context).remove(KEY_RESTORE_PEAK_RATE)

    fun restoreGamePackage(context: Context): String? = store(context).get(KEY_RESTORE_GAME_PACKAGE)


    fun clearRestoreGamePackage(context: Context): Boolean =
        store(context).remove(KEY_RESTORE_GAME_PACKAGE)


    // endregion
}
