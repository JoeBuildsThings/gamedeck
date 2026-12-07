package com.joebuildsthings.gamedeck.core.recovery

import com.joebuildsthings.gamedeck.shell.ShellPolicy

/** The user's refresh rate settings before Boost changed them. Null means the key was unset. */
data class RefreshOriginal(val min: String?, val peak: String?)

/** How one refresh rate setting goes back to what the user had. */
sealed interface SettingRestore {
    data class Put(val value: String) : SettingRestore
    data object Delete : SettingRestore
}

/**
 * Pure rules behind the restore snapshot, unit tested.
 *
 * Every tool writes the user's original value to storage before it changes a system setting,
 * and clears it only after the original is back. A snapshot that is still there when nothing
 * in this process holds the setting was left by a process kill, and is restored on startup.
 */
object RestoreRules {

    /** A snapshot is stale when it exists but nothing in this process is holding the setting. */
    fun isStale(heldInProcess: Boolean, snapshotDirty: Boolean): Boolean = snapshotDirty && !heldInProcess

    /**
     * Unset originals are deleted. So are originals outside the range the privileged service
     * accepts (many phones store 0.0); deleting the key brings back the platform default.
     */
    fun planSetting(original: String?): SettingRestore {
        if (original == null) return SettingRestore.Delete
        return try {
            SettingRestore.Put(ShellPolicy.requireRate(original))
        } catch (_: IllegalArgumentException) {
            SettingRestore.Delete
        }
    }
}
