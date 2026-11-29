package com.joebuildsthings.gamedeck.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
        fun update(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, LastGameWidget::class.java))
                ids.forEach { manager.updateAppWidget(it, build(context)) }
            }
        }

        private fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_last_game)
            val pkg = GameDeckPrefs.lastGame(context)
            val pm = context.packageManager
            val info = pkg?.let { runCatching { pm.getApplicationInfo(it, 0) }.getOrNull() }
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (pkg != null && info != null) {
                views.setTextViewText(R.id.widget_title, pm.getApplicationLabel(info))
                views.setTextViewText(R.id.widget_subtitle, GameDeckPrefs.lastSummary(context) ?: context.getString(R.string.widget_ready))
                runCatching { views.setImageViewBitmap(R.id.widget_icon, pm.getApplicationIcon(info).toBitmap(128, 128)) }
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
