package com.joebuildsthings.gamedeck.core.games

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import com.joebuildsthings.gamedeck.core.state.GameSession
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class AppEntry(
    val label: String,
    val packageName: String,
    val icon: Bitmap?,
    /** Vibrant color pulled from the icon, used to tint the game card. ARGB. */
    val accent: Int?,
    val isGame: Boolean
)

/**
 * The lobby's games: apps that declare the game category, plus apps the user added,
 * minus games the user removed. Visibility comes from the launcher <queries> entry,
 * so QUERY_ALL_PACKAGES is not needed.
 */
object GameLibrary {

    private const val ICON_PX = 192

    private val _games = MutableStateFlow<List<AppEntry>>(emptyList())
    val games: StateFlow<List<AppEntry>> = _games.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Pure merge rule, unit tested. */
    fun merge(detected: Set<String>, added: Set<String>, hidden: Set<String>): Set<String> =
        (detected - hidden) + added

    suspend fun refresh(context: Context) {
        val list = withContext(Dispatchers.IO) {
            val members = libraryPackages(context)
            launchable(context)
                .filter { it.activityInfo.packageName in members }
                .map { toEntry(context, it) }
                .sortedBy { it.label.lowercase() }
        }
        _games.value = list
        _loading.value = false
    }

    /** Library membership without icons; cheap enough for the detection service. */
    suspend fun libraryPackages(context: Context): Set<String> = withContext(Dispatchers.IO) {
        val detected = launchable(context)
            .filter { it.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME }
            .map { it.activityInfo.packageName }
            .toSet()
        merge(detected, GameDeckPrefs.addedPackages(context), GameDeckPrefs.hiddenPackages(context))
    }

    /** Every launchable app not already in the lobby, games first, for the add picker. */
    suspend fun addable(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val members = libraryPackages(context)
        launchable(context)
            .filter { it.activityInfo.packageName !in members }
            .map { toEntry(context, it, withAccent = false) }
            .sortedWith(compareByDescending<AppEntry> { it.isGame }.thenBy { it.label.lowercase() })
    }

    suspend fun add(context: Context, packages: Collection<String>) {
        val added = GameDeckPrefs.addedPackages(context) + packages
        val hidden = GameDeckPrefs.hiddenPackages(context) - packages.toSet()
        GameDeckPrefs.saveLibrary(context, added, hidden)
        refresh(context)
    }

    suspend fun remove(context: Context, packageName: String) {
        val added = GameDeckPrefs.addedPackages(context) - packageName
        val hidden = GameDeckPrefs.hiddenPackages(context) + packageName
        GameDeckPrefs.saveLibrary(context, added, hidden)
        refresh(context)
    }

    suspend fun session(context: Context, packageName: String, nowMs: Long): GameSession =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val info = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
            GameSession(
                packageName = packageName,
                label = info?.let { pm.getApplicationLabel(it).toString() } ?: packageName,
                icon = info?.let { runCatching { pm.getApplicationIcon(it).toBitmap(96, 96) }.getOrNull() },
                startedAtMs = nowMs
            )
        }

    private fun launchable(context: Context): List<ResolveInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val all = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return all
            .filter { it.activityInfo != null && it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
    }

    private fun toEntry(context: Context, info: ResolveInfo, withAccent: Boolean = true): AppEntry {
        val pm = context.packageManager
        val app = info.activityInfo.applicationInfo
        val icon = runCatching { pm.getApplicationIcon(app).toBitmap(ICON_PX, ICON_PX) }.getOrNull()
        val accent = if (withAccent && icon != null) {
            runCatching { Palette.from(icon).generate().let { it.vibrantSwatch ?: it.dominantSwatch }?.rgb }.getOrNull()
        } else {
            null
        }
        return AppEntry(
            label = pm.getApplicationLabel(app).toString().trim().ifEmpty { app.packageName },
            packageName = app.packageName,
            icon = icon,
            accent = accent,
            isGame = app.category == ApplicationInfo.CATEGORY_GAME
        )
    }
}
