package com.joebuildsthings.gamedeck.screens

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.theme.*

@Composable
fun SettingsScreen(onRequestOverlay: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activeAccent by GameDeckState.accent.collectAsState()
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var batteryWhitelisted by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayOk = Settings.canDrawOverlays(context)
                batteryWhitelisted = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "SYSTEM CONFIG // PERMISSIONS",
            color = MutedGrey,
            fontSize = 10.sp,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        SettingsRow(
            label = "FLOATING OVERLAY PERMISSION",
            status = if (overlayOk) "GRANTED" else "REQUIRED",
            ok = overlayOk,
            accent = activeAccent.accent,
            onClick = { onRequestOverlay() }
        )

        SettingsRow(
            label = "BATTERY OPTIMIZATION EXEMPTION",
            status = if (batteryWhitelisted) "EXEMPT" else "CONFIGURE",
            ok = batteryWhitelisted,
            accent = CyberCyan,
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        )

        Spacer(Modifier.height(4.dp))
        Text(
            text = "BUILD SPECIFICATION",
            color = MutedGrey,
            fontSize = 10.sp,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        InfoRow("VERSION", BuildConfig.VERSION_NAME, activeAccent.accent)
        InfoRow("PACKAGE", BuildConfig.APPLICATION_ID, activeAccent.accent)
        InfoRow("DEVELOPER", "JoeBuildsThings", activeAccent.accent)
        InfoRow("ARCHITECTURE", "Compose + WindowManager + IO Coroutines", activeAccent.accent)
    }
}

@Composable
private fun SettingsRow(
    label: String,
    status: String,
    ok: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    MechaFrame(
        accentColor = if (ok) accent else WarnAmber,
        bgColor = PanelDark,
        cutDp = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = InkLight,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .background(if (ok) SuccessGreenDim else WarnAmber.copy(alpha = 0.2f))
                    .border(1.dp, if (ok) SuccessGreen else WarnAmber)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = status,
                    color = if (ok) SuccessGreen else WarnAmber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, accent: Color) {
    MechaFrame(
        accentColor = LineDark,
        bgColor = PanelDark,
        cutDp = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MutedGrey,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = value,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
