package com.joebuildsthings.gamedeck.core.games

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledGame(
    val label: String,
    val packageName: String
)

object InstalledGamesRepository {

    suspend fun loadInstalledGames(context: Context): List<InstalledGame> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        resolved
            .asSequence()
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { info ->
                info.packageName != context.packageName &&
                    info.category == ApplicationInfo.CATEGORY_GAME
            }
            .map { info ->
                InstalledGame(
                    label = pm.getApplicationLabel(info).toString().trim().ifEmpty { info.packageName },
                    packageName = info.packageName
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
