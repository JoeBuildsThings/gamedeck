package com.joebuildsthings.gamedeck.shell

import com.joebuildsthings.gamedeck.core.tune.GameTune

/**
 * The whole privileged surface, as data. Pure Kotlin so every rule is unit tested.
 *
 * Every argument that crosses the Binder boundary is untrusted. Each `require` function
 * either returns a canonical value or throws [IllegalArgumentException], which Binder carries
 * back to the caller. Commands are built as fixed argument arrays for native binaries
 * (`cmd`); nothing is ever passed to a shell interpreter, so quoting and
 * metacharacters have no meaning.
 */
object ShellPolicy {
    const val CMD = "/system/bin/cmd"

    /** Keeps every reply far below the 1 MB Binder transaction buffer. */
    const val MAX_OUTPUT_BYTES = 256 * 1024
    const val TIMEOUT_SECONDS = 4L

    const val MIN_REFRESH_RATE = "min_refresh_rate"
    const val PEAK_REFRESH_RATE = "peak_refresh_rate"
    val SETTING_KEYS = setOf(MIN_REFRESH_RATE, PEAK_REFRESH_RATE)

    const val MIN_RATE_HZ = 30f
    const val MAX_RATE_HZ = 240f

    private const val MAX_PACKAGE_LENGTH = 255
    private val PACKAGE_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun requireKey(key: String?): String {
        require(key != null && key in SETTING_KEYS) { "Setting key is not allowed" }
        return key
    }

    /** A finite refresh rate between 30 and 240 Hz, returned in canonical form ("120.0"). */
    fun requireRate(value: String?): String {
        val rate = value?.trim()?.toFloatOrNull()
        require(rate != null && rate.isFinite() && rate in MIN_RATE_HZ..MAX_RATE_HZ) { "Refresh rate is out of range" }
        return rate.toString()
    }

    /** ASCII letters, digits, dots and underscores only, in Java package form. */
    fun requirePackage(packageName: String?): String {
        require(
            packageName != null &&
                packageName.length <= MAX_PACKAGE_LENGTH &&
                PACKAGE_PATTERN.matches(packageName)
        ) { "Package name is not valid" }
        return packageName
    }

    fun putSetting(key: String?, value: String?) =
        listOf(CMD, "settings", "put", "system", requireKey(key), requireRate(value))

    fun deleteSetting(key: String?) = listOf(CMD, "settings", "delete", "system", requireKey(key))

    /** What GameDeck may be given for good: frame times, and one switch for battery saver. */
    val GRANTS = listOf("android.permission.DUMP", "android.permission.WRITE_SECURE_SETTINGS")

    /** The package is GameDeck's own, taken from the service's context and never from a caller. */
    fun grant(ownPackage: String, permission: String): List<String> {
        require(permission in GRANTS) { "Permission is not allowed" }
        return listOf(CMD, "package", "grant", requirePackage(ownPackage), permission)
    }

    /** Android's own rule decides what is spare: nothing visible, playing or holding a service. */
    fun closeSpareApps() = listOf(CMD, "activity", "kill-all")

    fun resetGame(packageName: String?) = listOf(CMD, "game", "reset", requirePackage(packageName))

    fun standardGameMode(packageName: String?) = listOf(CMD, "game", "mode", "standard", requirePackage(packageName))

    /**
     * Android 14 and newer. Options that stay at their default are left out: there
     * "disable" ends in a NumberFormatException instead of a reset.
     */
    fun setGame(packageName: String?, resolution: Int, frameCap: Int): List<String> {
        require(resolution in GameTune.RESOLUTIONS && frameCap in GameTune.FRAME_CAPS) { "Game settings are not allowed" }
        val tune = GameTune(resolution, frameCap)
        require(!tune.isDefault) { "Nothing to set" }
        return buildList {
            add(CMD); add("game"); add("set")
            if (resolution != GameTune.FULL) { add("--downscale"); add(tune.ratio) }
            if (frameCap != GameTune.NO_CAP) { add("--fps"); add(frameCap.toString()) }
            add(requirePackage(packageName))
        }
    }

    fun readGame(packageName: String?) = listOf(CMD, "game", "list-configs", requirePackage(packageName))
}
