package com.joebuildsthings.gamedeck.core.games

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import com.joebuildsthings.gamedeck.core.state.GameSession
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AppEntry(
    val label: String,
    val packageName: String,
    val icon: Bitmap?,
    val isGame: Boolean
)

/**
 * The lobby's games: apps that declare the game category, plus apps the user added,
 * minus games the user removed. Visibility comes from the launcher <queries> entry,
 * so QUERY_ALL_PACKAGES is not needed. Icons are cached per package version, so returning
 * to the app does not decode every icon again.
 */
object GameLibrary {

    private const val ICON_PX = 144

    private val _games = MutableStateFlow<List<AppEntry>>(emptyList())
    val games: StateFlow<List<AppEntry>> = _games.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private class Cached(val version: Long, val entry: AppEntry)
    private val cache = ConcurrentHashMap<String, Cached>()

    /** Pure merge rule, unit tested. */
    fun merge(detected: Set<String>, added: Set<String>, hidden: Set<String>): Set<String> =
        (detected - hidden) + added

    suspend fun refresh(context: Context) {
        val list = withContext(Dispatchers.IO) {
            val all = launchable(context)
            val members = membersOf(context, all)
            all.filter { it.activityInfo.packageName in members }
                .map { entryFor(context, it) }
                .sortedBy { it.label.lowercase() }
        }
        _games.value = list
        _loading.value = false
    }

    /** Library membership without icons; cheap enough for the detection service. */
    suspend fun libraryPackages(context: Context): Set<String> = withContext(Dispatchers.IO) {
        membersOf(context, launchable(context))
    }

    /** Every launchable app not already in the lobby, games first, for the add picker. */
    suspend fun addable(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val all = launchable(context)
        val members = membersOf(context, all)
        all.filter { it.activityInfo.packageName !in members }
            .map { entryFor(context, it) }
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
                icon = cache[packageName]?.entry?.icon
                    ?: info?.let { runCatching { pm.getApplicationIcon(it).toBitmap(96, 96) }.getOrNull() },
                startedAtMs = nowMs
            )
        }

    private fun membersOf(context: Context, all: List<ResolveInfo>): Set<String> {
        val detected = all
            .filter { it.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_GAME }
            .map { it.activityInfo.packageName }
            .toSet()
        return merge(detected, GameDeckPrefs.addedPackages(context), GameDeckPrefs.hiddenPackages(context))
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

    private fun entryFor(context: Context, info: ResolveInfo): AppEntry {
        val pm = context.packageManager
        val app = info.activityInfo.applicationInfo
        val version = runCatching { pm.getPackageInfo(app.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        cache[app.packageName]?.let { if (it.version == version) return it.entry }
        val entry = AppEntry(
            label = pm.getApplicationLabel(app).toString().trim().ifEmpty { app.packageName },
            packageName = app.packageName,
            icon = runCatching { pm.getApplicationIcon(app).toBitmap(ICON_PX, ICON_PX) }.getOrNull(),
            isGame = app.category == ApplicationInfo.CATEGORY_GAME
        )
        cache[app.packageName] = Cached(version, entry)
        return entry
    }
}
