package com.joebuildsthings.gamedeck.core.update

import android.content.Context
import android.util.Log
import com.joebuildsthings.gamedeck.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Looks for a newer GitHub release on launch. Failures are logged and ignored. */
object UpdateChecker {

    private const val TAG = "GameDeckUpdate"
    private const val PREFS = "gamedeck_update"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_DISMISSED = "dismissed_tag"
    private const val ENDPOINT = "https://api.github.com/repos/JoeBuildsThings/gamedeck/releases/latest"
    private const val TIMEOUT_MS = 8000
    private const val MAX_BODY_BYTES = 512 * 1024
    private const val THROTTLE_MS = 6L * 60L * 60L * 1000L

    private val _available = MutableStateFlow<ReleaseInfo?>(null)
    val available: StateFlow<ReleaseInfo?> = _available.asStateFlow()

    suspend fun check(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (!force && now - last in 0L until THROTTLE_MS) return
        try {
            val info = withContext(Dispatchers.IO) { fetch() }
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            if (info != null &&
                VersionCompare.isNewer(info.tag, BuildConfig.VERSION_NAME) &&
                info.tag != prefs.getString(KEY_DISMISSED, null)
            ) {
                _available.value = info
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Log.w(TAG, "Update check failed", e)
        }
    }

    fun dismiss(context: Context) {
        val tag = _available.value?.tag
        if (tag != null) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_DISMISSED, tag).apply()
        }
        _available.value = null
    }

    private fun fetch(): ReleaseInfo? {
        val connection = URL(ENDPOINT).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "GameDeck/${BuildConfig.VERSION_NAME}")
            val code = connection.responseCode
            if (code != 200) {
                Log.w(TAG, "Update check got HTTP $code")
                return null
            }
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (out.size() < MAX_BODY_BYTES) {
                    val want = minOf(buffer.size, MAX_BODY_BYTES - out.size())
                    val read = input.read(buffer, 0, want)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
            }
            return ReleaseParser.parse(out.toString(Charsets.UTF_8.name()))
        } finally {
            connection.disconnect()
        }
    }
}
