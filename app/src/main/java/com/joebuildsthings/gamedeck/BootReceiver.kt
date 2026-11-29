package com.joebuildsthings.gamedeck

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/**
 * Restarts game detection after a reboot or an app update. Boot completion is one of the
 * exemptions that lets a foreground service start from the background.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!GameDeckPrefs.isAutoDetect(context) || !Settings.canDrawOverlays(context) || !UsageAccess.isGranted(context)) return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_START_AUTO)
            )
        }.onFailure { CrashLog.record(context, "BootReceiver", it) }
    }
}
