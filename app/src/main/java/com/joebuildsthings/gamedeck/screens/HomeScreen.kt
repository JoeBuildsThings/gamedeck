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
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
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
    val overlayRunning by GameDeckState.overlayRunning.collectAsState()
    val stats by TelemetryRepository.snapshot.collectAsState()

    var hasPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = Settings.canDrawOverlays(context)
                scope.launch { TelemetryRepository.sample(context) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(overlayRunning) {
        while (!overlayRunning) {
            TelemetryRepository.sample(context)
            delay(2000L)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgDark)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MechaFrame(
            accentColor = activeAccent.accent,
            bgColor = PanelDark,
            cutDp = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .background(activeAccent.accent)
                        )
                        Text(
                            text = "GAMEDECK // TELEMETRY CORE",
                            color = activeAccent.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = "ANDROID FLOATING OVERLAY CONSOLE",
                        color = MutedGrey,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Box(
                    Modifier
                        .background(activeAccent.dimBg)
                        .border(1.dp, activeAccent.accent)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = activeAccent.title,
                        color = activeAccent.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        SectionHeader(
            leftTitle = "01 // HUD ACCENT",
            rightStatus = activeAccent.subtitle.uppercase(),
            accentColor = activeAccent.accent
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            leftTitle = "02 // FLOATING HUD SERVICE",
            rightStatus = if (overlayRunning) "HUD ACTIVE" else if (hasPermission) "STANDBY" else "LOCKED",
            accentColor = if (overlayRunning) SuccessGreen else if (hasPermission) CyberCyan else WarnAmber
        )

        MechaFrame(
            accentColor = if (overlayRunning) activeAccent.accent else LineBright,
            bgColor = PanelDark,
            cutDp = 12.dp,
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
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "OVERLAY SERVICE",
                            color = InkLight,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = when {
                                !hasPermission -> "PERMISSION REQUIRED: TAP SWITCH TO GRANT"
                                overlayRunning -> "RUNNING: TAP FLOATING PILL TO EXPAND"
                                else -> "READY: START FLOATING TELEMETRY PILL"
                            },
                            color = when {
                                !hasPermission -> WarnAmber
                                overlayRunning -> SuccessGreen
                                else -> MutedGrey
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Switch(
                        checked = overlayRunning,
                        onCheckedChange = { wantOn ->
                            if (!hasPermission) {
                                onRequestOverlay()
                            } else {
                                onToggleOverlay(wantOn)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgDark,
                            checkedTrackColor = activeAccent.accent,
                            uncheckedThumbColor = MutedGrey,
                            uncheckedTrackColor = LineDark
                        )
                    )
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(BgDark)
                        .border(1.dp, LineDark)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "HUD PILL PREVIEW",
                            color = MutedGrey,
                            fontSize = 9.sp,
                            letterSpacing = 1.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Tap pill in game for Reticle + Lock",
                            color = LineBright,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    MechaFrame(
                        accentColor = activeAccent.accent,
                        bgColor = PanelDark,
                        cutDp = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(12.dp)
                                    .background(activeAccent.accent)
                            )
                            Text(
                                text = "${stats.displayHz}HZ | ${stats.formattedTempC}°C",
                                color = InkLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        SectionHeader(
            leftTitle = "03 // LIVE DEVICE TELEMETRY",
            rightStatus = stats.cpuAvgMhz?.let { "$it MHz" } ?: "SYSFS LOCKED",
            accentColor = activeAccent.accent
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MechaTelemetryCard(
                label = "DISPLAY",
                value = "${stats.displayHz}",
                unit = "HZ",
                subText = "ACTIVE PANEL RATE",
                loadPercent = ((stats.displayHz / 120f) * 100f).toInt().coerceIn(25, 100),
                accent = activeAccent.accent,
                modifier = Modifier.weight(1f)
            )
            MechaTelemetryCard(
                label = "CPU CLOCK",
                value = stats.cpuLoadPercent?.let { "$it%" } ?: "LOCKED",
                unit = stats.cpuAvgMhz?.let { "${it}MHz" } ?: "SELINUX",
                subText = if (stats.cpuLoadPercent != null) "SCALING RATIO" else "KERNEL READ DENIED",
                loadPercent = stats.cpuLoadPercent ?: 0,
                accent = activeAccent.accent,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MechaTelemetryCard(
                label = "MEMORY",
                value = "${stats.ramLoadPercent}%",
                unit = "${stats.ramUsedGb}/${stats.ramTotalGb}G",
                subText = "SYSTEM RAM IN USE",
                loadPercent = stats.ramLoadPercent,
                accent = CyberCyan,
                modifier = Modifier.weight(1f)
            )
            MechaTelemetryCard(
                label = "THERMAL",
                value = "${stats.formattedTempC}°C",
                unit = "BAT ${stats.batteryPercent}%",
                subText = "SAFE LIMIT: 45°C",
                loadPercent = (stats.batteryTempC * 2f).toInt().coerceIn(0, 100),
                accent = WarnAmber,
                modifier = Modifier.weight(1f)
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
            .height(92.dp)
            .clickable { onClick() }
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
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
                    fontSize = 13.sp,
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
