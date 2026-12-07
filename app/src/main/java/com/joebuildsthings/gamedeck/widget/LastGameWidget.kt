package com.joebuildsthings.gamedeck.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.joebuildsthings.gamedeck.MainActivity
import com.joebuildsthings.gamedeck.R
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs

/** Home screen widget: the last game played, its last session, and one tap to play again. */
class LastGameWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        private const val ICON_PX = 96

        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LastGameWidget::class.java))
            try {
                ids.forEach { manager.updateAppWidget(it, build(context)) }
            } catch (e: RuntimeException) {
                Log.w("GameDeckWidget", "Widget update failed", e)
            }
        }

        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_last_game)
            val pkg = GameDeckPrefs.lastGame(context)
            val pm = context.packageManager
            // The last game may have been uninstalled; the widget then falls back to opening the app.
            val info = pkg?.let {
                try {
                    pm.getApplicationInfo(it, 0)
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (pkg != null && info != null) {
                views.setTextViewText(R.id.widget_title, pm.getApplicationLabel(info))
                views.setTextViewText(R.id.widget_subtitle, GameDeckPrefs.lastSummary(context) ?: context.getString(R.string.widget_ready))
                views.setImageViewBitmap(R.id.widget_icon, pm.getApplicationIcon(info).toBitmap(ICON_PX, ICON_PX))
                intent.setAction(MainActivity.ACTION_PLAY).putExtra(MainActivity.EXTRA_PACKAGE, pkg)
            }
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            return views
        }
    }
}
