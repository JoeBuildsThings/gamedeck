package com.joebuildsthings.gamedeck.core.frames

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import java.io.File
import java.io.RandomAccessFile

/** Frames per second over the last second, and the rate of the slowest one percent of frames. */
data class FpsReading(
    val fps: Float,
    val lowFps: Float,
    /** How long each of the newest frames stayed on screen, in milliseconds, oldest first. */
    val frameMs: List<Float> = emptyList()
)

/**
 * Reads the real frame rate of a game by asking Android's compositor directly: one Binder call into
 * a private file, with no process launched. The permission is granted once, through Shizuku or adb,
 * and survives reboots, so Shizuku does not have to be running while the player plays.
 *
 * Every method but [isAllowed] blocks: never call them on the main thread.
 */
class FpsMeter(context: Context) {
    private val app = context.applicationContext
    private val compositor = Compositor(File(app.cacheDir, "frames"))
    private var packageName: String? = null
    private var layers: List<String> = emptyList()
    private var misses = 0

    /**
     * True once GameDeck may read frame times. The compositor remembers a refusal until the next
     * reboot, so it must never be asked before this is true.
     */
    fun isAllowed(): Boolean = isAllowed(app)

    /** Null when access is missing or the game has no layer yet. */
    fun read(packageName: String): FpsReading? {
        if (!isAllowed()) return null
        if (packageName != this.packageName) {
            this.packageName = packageName
            layers = emptyList()
            misses = 0
        }
        // A recreated surface gets a new layer name; the old one reads empty or frozen.
        if (layers.isEmpty() || misses >= MAX_MISSES) {
            layers = compositor.dump("--list")?.let { FrameTimes.pickLayers(it, packageName) }.orEmpty()
            misses = 0
        }
        // Taken before the call: every frame up to this instant is in the reply.
        val now = System.nanoTime()
        for (layer in layers.take(MAX_LAYERS)) {
            val reading = compositor.dump("--latency", layer)?.let { FrameTimes.parseLatency(it, now) } ?: continue
            if (reading.fps > 0f) {
                misses = 0
                return reading
            }
        }
        misses++
        return if (layers.isEmpty()) null else FpsReading(0f, 0f)
    }

    companion object {
        private const val MAX_MISSES = 3
        private const val MAX_LAYERS = 3

        fun isAllowed(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * The one door to SurfaceFlinger. It may write into a file that an app hands over, but not into an
 * app's pipe, so replies go through a private file that is emptied before it ever reaches flash.
 */
private class Compositor(private val folder: File) {
    private var failed = false

    private val binder: IBinder? by lazy {
        @SuppressLint("PrivateApi")
        val service = runCatching {
            Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "SurfaceFlinger") as? IBinder
        }
        service.exceptionOrNull()?.let { Log.w(TAG, "No access to the compositor on this phone", it) }
        service.getOrNull()
    }

    fun dump(vararg args: String): String? {
        val target = binder ?: return null
        return try {
            folder.mkdirs()
            RandomAccessFile(File(folder, "reply"), "rw").use { file ->
                file.setLength(0)
                target.dump(file.fd, args)
                val size = minOf(file.length(), MAX_BYTES).toInt()
                // The compositor writes at the shared offset, which now sits at the end.
                file.seek(0)
                val bytes = ByteArray(size).also { file.readFully(it) }
                file.setLength(0)
                String(bytes, Charsets.UTF_8).takeUnless { it.startsWith("Permission Denial") }
            }
        } catch (e: Exception) {
            // Once is enough: this runs every second while the panel is open.
            if (!failed) Log.w(TAG, "Reading frame times failed", e)
            failed = true
            null
        }
    }

    private companion object {
        const val TAG = "GameDeckFrames"
        const val MAX_BYTES = 256L * 1024
    }
}
