package com.joebuildsthings.gamedeck.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.ui.components.Hairline
import com.joebuildsthings.gamedeck.ui.components.ListRow
import com.joebuildsthings.gamedeck.ui.components.Panel
import com.joebuildsthings.gamedeck.ui.components.SectionLabel
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn

private const val SOURCE_URL = "https://github.com/JoeBuildsThings/gamedeck"

@Composable
fun SettingsScreen(onRequestOverlay: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var batteryExempt by remember { mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName)) }
    var notificationsOk by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayOk = Settings.canDrawOverlays(context)
                batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                notificationsOk = NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(horizontal = 16.dp, vertical = 20.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))

        SectionLabel("Permissions")
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            ListRow(
                label = "Overlay",
                value = if (overlayOk) "Allowed" else "Off",
                valueColor = if (overlayOk) TextMid else Warn,
                onClick = onRequestOverlay
            )
            Hairline()
            ListRow(
                label = "Notifications",
                value = if (notificationsOk) "Allowed" else "Off",
                onClick = { openSafely(context, notificationSettings(context)) }
            )
            Hairline()
            ListRow(
                label = "Battery optimization",
                value = if (batteryExempt) "Exempt" else "On",
                onClick = { openSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            )
        }

        Spacer(Modifier.height(4.dp))
        SectionLabel("About")
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            ListRow("Version", BuildConfig.VERSION_NAME)
            Hairline()
            ListRow(
                label = "Source code",
                value = "GitHub",
                valueColor = BlueText,
                onClick = { openSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) }
            )
        }
    }
}

private fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

private fun openSafely(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
