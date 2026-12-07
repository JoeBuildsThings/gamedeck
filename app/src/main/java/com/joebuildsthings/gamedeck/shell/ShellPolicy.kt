package com.joebuildsthings.gamedeck.shell

/**
 * The whole privileged surface, as data. Pure Kotlin so every rule is unit tested.
 *
 * Every argument that crosses the Binder boundary is untrusted. Each `require` function
 * either returns a canonical value or throws [IllegalArgumentException], which Binder carries
 * back to the caller. Commands are built as fixed argument arrays for native binaries
 * (`cmd`, `dumpsys`); nothing is ever passed to a shell interpreter, so quoting and
 * metacharacters have no meaning.
 */
object ShellPolicy {
    const val CMD = "/system/bin/cmd"
    const val DUMPSYS = "/system/bin/dumpsys"

    /** Keeps every reply far below the 1 MB Binder transaction buffer. */
    const val MAX_OUTPUT_BYTES = 256 * 1024
    const val TIMEOUT_SECONDS = 4L

    const val MIN_REFRESH_RATE = "min_refresh_rate"
    const val PEAK_REFRESH_RATE = "peak_refresh_rate"
    val SETTING_KEYS = setOf(MIN_REFRESH_RATE, PEAK_REFRESH_RATE)

    const val MODE_PERFORMANCE = "performance"
    const val MODE_STANDARD = "standard"
    val GAME_MODES = setOf(MODE_PERFORMANCE, MODE_STANDARD)

    const val MIN_RATE_HZ = 30f
    const val MAX_RATE_HZ = 240f

    private const val MAX_PACKAGE_LENGTH = 255
    private const val MAX_LAYER_LENGTH = 512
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

    fun requireMode(mode: String?): String {
        require(mode != null && mode in GAME_MODES) { "Game mode is not allowed" }
        return mode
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

    /**
     * SurfaceFlinger layer names legitimately contain spaces, brackets, slashes and '#'.
     * They travel as one argument, so only control characters and null bytes are refused.
     */
    fun requireLayer(layer: String?): String {
        require(
            !layer.isNullOrEmpty() &&
                layer.length <= MAX_LAYER_LENGTH &&
                layer.none { it.code < 0x20 || it.code == 0x7F }
        ) { "Layer name is not valid" }
        return layer
    }

    fun getSetting(key: String?) = listOf(CMD, "settings", "get", "system", requireKey(key))

    fun putSetting(key: String?, value: String?) =
        listOf(CMD, "settings", "put", "system", requireKey(key), requireRate(value))

    fun deleteSetting(key: String?) = listOf(CMD, "settings", "delete", "system", requireKey(key))

    fun gameMode(mode: String?, packageName: String?) =
        listOf(CMD, "game", "mode", requireMode(mode), requirePackage(packageName))

    fun killCachedApps() = listOf(CMD, "activity", "kill-all")

    fun listLayers() = listOf(DUMPSYS, "SurfaceFlinger", "--list")

    fun layerLatency(layer: String?) = listOf(DUMPSYS, "SurfaceFlinger", "--latency", requireLayer(layer))

    /** `settings get` prints the literal word "null" for an unset key. */
    fun parseSetting(output: String): String? =
        output.trim().takeUnless { it.isEmpty() || it == "null" }
}
