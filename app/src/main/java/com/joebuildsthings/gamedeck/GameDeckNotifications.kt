package com.joebuildsthings.gamedeck

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** GameDeck's one quiet notification channel, shared by the service and the boot receiver. */
object GameDeckNotifications {
    private const val TAG = "GameDeckNotify"
    private const val CHANNEL_ID = "gamedeck_overlay"
    const val SERVICE_ID = 1
    private const val RESUME_ID = 2

    fun serviceNotification(context: Context): Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_watching))
            .setSmallIcon(R.drawable.ic_stat_gamedeck)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /**
     * Shown when Android refuses to start detection after a reboot. Opening the app from it
     * starts detection from the foreground, which is always allowed.
     */
    fun showResume(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Notifications are off; detection resumes the next time GameDeck opens")
            return
        }
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_resume))
            .setSmallIcon(R.drawable.ic_stat_gamedeck)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        NotificationManagerCompat.from(context).notify(RESUME_ID, notification)
    }

    fun cancelResume(context: Context) {
        NotificationManagerCompat.from(context).cancel(RESUME_ID)
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun ensureChannel(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.overlay_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                enableVibration(false)
            }
        )
    }
}
