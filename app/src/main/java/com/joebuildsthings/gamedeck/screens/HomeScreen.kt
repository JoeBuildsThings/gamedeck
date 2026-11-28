package com.joebuildsthings.gamedeck.screens

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.HudAccent
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.thermalColor
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.components.NeonGauge
import com.joebuildsthings.gamedeck.ui.components.NeonStrip
import com.joebuildsthings.gamedeck.ui.components.ProfileSelector
import com.joebuildsthings.gamedeck.ui.components.PulsingDot
import com.joebuildsthings.gamedeck.ui.components.SegmentedLoadBar
import com.joebuildsthings.gamedeck.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onRequestOverlay: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val activeAccent by GameDeckState.accent.collectAsState()
    val profile by GameDeckState.profile.collectAsState()
    val overlayRunning by GameDeckState.overlayRunning.collectAsState()
    val stats by TelemetryRepository.snapshot.collectAsState()

    var hasPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = Settings.canDrawOverlays(context)
                scope.launch { safeSample(context) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(overlayRunning) {
        while (!overlayRunning) {
            safeSample(context)
            delay(2000L)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero: gauge cluster
        MechaFrame(
            accentColor = activeAccent.accent,
            bgColor = PanelDark.copy(alpha = 0.85f),
            cutDp = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GAME SPACE",
                            color = InkLight,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 3.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "PROFILE // ${profile.title}",
                            color = activeAccent.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    StatusChip(
                        text = when {
                            overlayRunning -> "LIVE"
                            hasPermission -> "STANDBY"
                            else -> "LOCKED"
                        },
                        color = when {
                            overlayRunning -> SuccessGreen
                            hasPermission -> activeAccent.accent
                            else -> WarnAmber
                        }
                    )
                }

                NeonStrip(activeAccent.accent)

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    NeonGauge(
                        fraction = (stats.cpuLoadPercent ?: 0) / 100f,
                        value = stats.cpuLoadPercent?.let { "$it" } ?: "--",
                        unit = stats.cpuAvgMhz?.let { "${it}MHZ" } ?: "LOCKED",
                        label = "CPU",
                        color = activeAccent.accent,
                        diameter = 96.dp
                    )
                    NeonGauge(
                        fraction = stats.batteryTempC / 50f,
                        value = stats.formattedTempC,
                        unit = "°C",
                        label = "THERMAL",
                        color = thermalColor(stats.batteryTempC, activeAccent.accent),
                        diameter = 96.dp
                    )
                    NeonGauge(
                        fraction = stats.ramLoadPercent / 100f,
                        value = "${stats.ramLoadPercent}",
                        unit = "${stats.ramUsedGb}/${stats.ramTotalGb}G",
                        label = "RAM",
                        color = activeAccent.accent,
                        diameter = 96.dp
                    )
                }
            }
        }

        // Engage button
        EngageButton(
            running = overlayRunning,
            hasPermission = hasPermission,
            accent = activeAccent.accent,
            onClick = {
                if (!hasPermission) onRequestOverlay() else onToggleOverlay(!overlayRunning)
            }
        )

        SectionHeader(
            leftTitle = "01 // PERFORMANCE PROFILE",
            rightStatus = profile.tagline.uppercase(),
            accentColor = activeAccent.accent
        )
        ProfileSelector(
            selected = profile,
            accent = activeAccent.accent,
            onSelect = { GameDeckState.setProfile(context, it) }
        )

        SectionHeader(
            leftTitle = "02 // HUD ACCENT",
            rightStatus = activeAccent.subtitle.uppercase(),
            accentColor = activeAccent.accent
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudAccent.entries.forEach { item ->
                HudAccentCard(
                    item = item,
                    selected = activeAccent == item,
                    modifier = Modifier.weight(1f),
                    onClick = { GameDeckState.setAccent(context, item) }
                )
            }
        }

        SectionHeader(
            leftTitle = "03 // DEVICE TELEMETRY",
            rightStatus = stats.cpuAvgMhz?.let { "$it MHz" } ?: "SYSFS LOCKED",
            accentColor = activeAccent.accent
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MechaTelemetryCard(
                label = "DISPLAY",
                value = "${stats.displayHz}",
                unit = "HZ",
                subText = "ACTIVE PANEL RATE",
                loadPercent = ((stats.displayHz / 144f) * 100f).toInt().coerceIn(0, 100),
                accent = activeAccent.accent,
                modifier = Modifier.weight(1f)
            )
            MechaTelemetryCard(
                label = "BATTERY",
                value = "${stats.batteryPercent}%",
                unit = "${stats.formattedTempC}°C",
                subText = "SAFE LIMIT: 45°C",
                loadPercent = stats.batteryPercent,
                accent = if (stats.batteryPercent <= 15) AccentRed else SuccessGreen,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Telemetry must never crash the UI; a failed sample just keeps the last snapshot. */
private suspend fun safeSample(context: android.content.Context) {
    try {
        TelemetryRepository.sample(context)
    } catch (c: kotlinx.coroutines.CancellationException) {
        throw c
    } catch (ignored: Throwable) {
        // keep last snapshot
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Row(
        Modifier
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PulsingDot(color, size = 6.dp)
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.5.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun EngageButton(
    running: Boolean,
    hasPermission: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val color = when {
        !hasPermission -> WarnAmber
        running -> AccentRed
        else -> accent
    }
    MechaFrame(
        accentColor = color,
        bgColor = color.copy(alpha = 0.16f),
        cutDp = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = when {
                        !hasPermission -> "GRANT OVERLAY ACCESS"
                        running -> "DISENGAGE GAME BAR"
                        else -> "ENGAGE GAME BAR"
                    },
                    color = InkLight,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = when {
                        !hasPermission -> "REQUIRED TO DRAW OVER GAMES"
                        running -> "EDGE TAB ACTIVE // TAP IT IN GAME"
                        else -> "FLOATING HUD + QUICK TOOLS"
                    },
                    color = color,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = if (running) "■" else "▶",
                color = color,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun SectionHeader(
    leftTitle: String,
    rightStatus: String,
    accentColor: Color
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftTitle,
            color = MutedGrey,
            fontSize = 10.sp,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = rightStatus,
            color = accentColor,
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun HudAccentCard(
    item: HudAccent,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    MechaFrame(
        accentColor = if (selected) item.accent else LineDark,
        bgColor = if (selected) item.dimBg else PanelDark,
        cutDp = 10.dp,
        modifier = modifier
            .height(78.dp)
            .clickable { onClick() }
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(if (selected) item.accent else LineBright)
                )
                Text(
                    text = if (selected) "ON" else "OFF",
                    color = if (selected) item.accent else MutedGrey,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    color = if (selected) InkLight else MutedGrey,
                    fontSize = 9.sp,
                    maxLines = 1,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = item.subtitle.uppercase(),
                    color = if (selected) item.accent else MutedGrey,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun MechaTelemetryCard(
    label: String,
    value: String,
    unit: String,
    subText: String,
    loadPercent: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    MechaFrame(
        accentColor = accent,
        bgColor = PanelDark,
        cutDp = 10.dp,
        modifier = modifier
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = MutedGrey,
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = unit,
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
            }

            Text(
                text = value,
                color = InkLight,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )

            SegmentedLoadBar(
                percent = loadPercent,
                accentColor = accent,
                segments = 12,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = subText,
                color = MutedGrey,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
