package com.joebuildsthings.gamedeck.core.games

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.ui.theme.IconTint
import com.joebuildsthings.gamedeck.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class AppEntry(
    val label: String,
    val packageName: String,
    val icon: Bitmap?,
    val isGame: Boolean,
    /** The colour this game lights the lobby in. */
    val tint: Int = Tint.DEFAULT
)

/**
 * The lobby's games: apps that declare the game category, plus apps the user added,
 * minus games the user removed. Visibility comes from the launcher <queries> entry,
 * so QUERY_ALL_PACKAGES is not needed. Lobby icons are decoded small and kept in a bounded
 * cache per package version, so returning to the app does not decode every icon again.
 */
object GameLibrary {

    /** Lobby icons draw at 46dp; 96px stays sharp up to xhdpi at a quarter of 192px memory. */
    private const val ICON_PX = 96
    private const val LARGE_ICON_PX = 256
    private const val CACHE_ENTRIES = 32

    private val _games = MutableStateFlow<List<AppEntry>>(emptyList())
    val games: StateFlow<List<AppEntry>> = _games.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private class Cached(val version: Long, val entry: AppEntry)
    private val cache = LruCache<String, Cached>(CACHE_ENTRIES)

    /** Pure merge rule, unit tested. */
    fun merge(detected: Set<String>, added: Set<String>, hidden: Set<String>): Set<String> =
        (detected - hidden) + added

    suspend fun refresh(context: Context) {
        val list = withContext(Dispatchers.IO) {
            val all = launchable(context)
            val members = membersOf(context, all)
            all.filter { it.activityInfo.packageName in members }
                .map { cachedEntryFor(context, it) }
                .sortedBy { it.label.lowercase() }
        }
        _games.value = list
        _loading.value = false
    }

    /** Library membership without icons. */
    suspend fun libraryPackages(context: Context): Set<String> = withContext(Dispatchers.IO) {
        membersOf(context, launchable(context))
    }

    /**
     * Every launchable app not already in the lobby, games first, for the add picker.
     * These icons are not cached: the picker is short lived and the list can be long.
     */
    suspend fun addable(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val all = launchable(context)
        val members = membersOf(context, all)
        all.filter { it.activityInfo.packageName !in members }
            .map { entryFor(context, it.activityInfo.applicationInfo) }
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

    /** One icon, large enough for the middle of the lobby. Not cached: only one is ever shown. */
    suspend fun largeIcon(context: Context, packageName: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            context.packageManager.getApplicationIcon(packageName).toBitmap(LARGE_ICON_PX, LARGE_ICON_PX)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /**
     * Drops every decoded icon while no screen shows them. The lobby refreshes on resume.
     */
    fun trimMemory() {
        cache.evictAll()
        _games.value = _games.value.map { it.copy(icon = null) }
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

    private fun cachedEntryFor(context: Context, info: ResolveInfo): AppEntry {
        val app = info.activityInfo.applicationInfo
        val version = try {
            context.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        } catch (_: PackageManager.NameNotFoundException) {
            0L
        }
        cache.get(app.packageName)?.let { if (it.version == version && it.entry.icon != null) return it.entry }
        return entryFor(context, app).also { cache.put(app.packageName, Cached(version, it)) }
    }

    private fun entryFor(context: Context, app: ApplicationInfo): AppEntry {
        val pm = context.packageManager
        val icon = pm.getApplicationIcon(app).toBitmap(ICON_PX, ICON_PX)
        val pixels = IntArray(ICON_PX * ICON_PX).also { icon.getPixels(it, 0, ICON_PX, 0, 0, ICON_PX, ICON_PX) }
        return AppEntry(
            label = pm.getApplicationLabel(app).toString().trim().ifEmpty { app.packageName },
            packageName = app.packageName,
            icon = icon,
            isGame = app.category == ApplicationInfo.CATEGORY_GAME,
            tint = IconTint.of(pixels)
        )
    }
}
