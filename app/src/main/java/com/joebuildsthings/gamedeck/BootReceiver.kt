package com.joebuildsthings.gamedeck

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/**
 * Restarts game detection after a reboot. Boot completion lets a specialUse foreground
 * service start from the background, including on Android 15. Some phones refuse anyway;
 * then a quiet notification offers to resume with one tap. App updates do not restart the
 * service: detection resumes the next time GameDeck is opened.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!GameDeckPrefs.isAutoDetect(context) || !Settings.canDrawOverlays(context) || !UsageAccess.isGranted(context)) return
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_START_AUTO)
            )
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException is an IllegalStateException.
            Log.w(TAG, "Detection was not allowed to start at boot; offering to resume", e)
            GameDeckNotifications.showResume(context)
        }
    }

    private companion object {
        const val TAG = "GameDeckBoot"
    }
}
