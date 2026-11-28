package com.joebuildsthings.gamedeck

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.HudAccent
import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.ui.components.GameBarTile
import com.joebuildsthings.gamedeck.ui.components.LabeledBar
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.components.NeonGauge
import com.joebuildsthings.gamedeck.ui.components.NeonStrip
import com.joebuildsthings.gamedeck.ui.components.ProfileSelector
import com.joebuildsthings.gamedeck.ui.components.PulsingDot
import com.joebuildsthings.gamedeck.ui.components.TileGlyph
import com.joebuildsthings.gamedeck.ui.theme.AccentRed
import com.joebuildsthings.gamedeck.ui.theme.GlassPanel
import com.joebuildsthings.gamedeck.ui.theme.InkLight
import com.joebuildsthings.gamedeck.ui.theme.MutedGrey
import com.joebuildsthings.gamedeck.ui.theme.SuccessGreen
import com.joebuildsthings.gamedeck.ui.theme.WarnAmber

/** Temperature colour ramp shared by the collapsed tab and the thermal gauge. */
internal fun thermalColor(tempC: Float, accent: Color): Color = when {
    tempC >= 44f -> AccentRed
    tempC >= 39f -> WarnAmber
    else -> accent
}

/**
 * In-game overlay. Collapsed it is a slim edge tab (snapped to the screen edge by the
 * service); tapped, it opens into a full game bar panel with gauges, profile and toggles.
 */
@Composable
fun FloatingGameBar(
    onSelectAccent: (HudAccent) -> Unit,
    onSelectProfile: (PerfProfile) -> Unit,
    onToggleCrosshair: (Boolean) -> Unit,
    onToggleDragLock: (Boolean) -> Unit,
    onResetPosition: () -> Unit,
    onCloseHud: () -> Unit
) {
    val accent by GameDeckState.accent.collectAsState()
    val profile by GameDeckState.profile.collectAsState()
    val stats by TelemetryRepository.snapshot.collectAsState()
    val crosshairOn by GameDeckState.crosshairOn.collectAsState()
    val dragLocked by GameDeckState.dragLocked.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.92f))
                .togetherWith(fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.92f))
        },
        label = "gamebar"
    ) { open ->
        if (!open) {
            EdgeTab(
                accent = accent.accent,
                hz = stats.displayHz,
                temp = stats.formattedTempC,
                tempColor = thermalColor(stats.batteryTempC, accent.accent),
                cpu = stats.cpuLoadPercent,
                onClick = { expanded = true }
            )
        } else {
            MechaFrame(
                accentColor = accent.accent,
                bgColor = GlassPanel,
                cutDp = 14.dp,
                modifier = Modifier.width(304.dp)
            ) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PulsingDot(accent.accent, size = 7.dp)
                            Column {
                                Text(
                                    "GAME BAR",
                                    color = InkLight,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 2.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    "${profile.title} // ${stats.displayHz}HZ PANEL",
                                    color = accent.accent,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Text(
                            "[ HIDE ]",
                            color = MutedGrey,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable { expanded = false }
                                .padding(6.dp)
                        )
                    }

                    NeonStrip(accent.accent)

                    // Gauge cluster
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        NeonGauge(
                            fraction = (stats.cpuLoadPercent ?: 0) / 100f,
                            value = stats.cpuLoadPercent?.let { "$it" } ?: "--",
                            unit = stats.cpuAvgMhz?.let { "${it}MHZ" } ?: "LOCKED",
                            label = "CPU",
                            color = accent.accent,
                            diameter = 80.dp,
                            valueSize = 16
                        )
                        NeonGauge(
                            fraction = (stats.batteryTempC / 50f),
                            value = stats.formattedTempC,
                            unit = "°C",
                            label = "THERMAL",
                            color = thermalColor(stats.batteryTempC, accent.accent),
                            diameter = 80.dp,
                            valueSize = 16
                        )
                        NeonGauge(
                            fraction = stats.ramLoadPercent / 100f,
                            value = "${stats.ramLoadPercent}",
                            unit = "${stats.ramUsedGb}G",
                            label = "RAM",
                            color = accent.accent,
                            diameter = 80.dp,
                            valueSize = 16
                        )
                    }

                    LabeledBar(
                        label = "BATTERY",
                        value = "${stats.batteryPercent}%",
                        percent = stats.batteryPercent,
                        accent = if (stats.batteryPercent <= 15) AccentRed else SuccessGreen
                    )

                    SectionLabel("PERFORMANCE PROFILE")
                    ProfileSelector(
                        selected = profile,
                        accent = accent.accent,
                        onSelect = onSelectProfile,
                        compact = true
                    )

                    SectionLabel("QUICK TOOLS")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GameBarTile("RETICLE", TileGlyph.RETICLE, crosshairOn, accent.accent, Modifier.weight(1f)) {
                            onToggleCrosshair(!crosshairOn)
                        }
                        GameBarTile("LOCK", TileGlyph.LOCK, dragLocked, WarnAmber, Modifier.weight(1f)) {
                            onToggleDragLock(!dragLocked)
                        }
                        GameBarTile("RESET", TileGlyph.RESET, false, accent.accent, Modifier.weight(1f)) {
                            onResetPosition()
                        }
                        GameBarTile("EXIT", TileGlyph.POWER, false, AccentRed, Modifier.weight(1f)) {
                            onCloseHud()
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel("ACCENT")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HudAccent.entries.forEach { item ->
                                val on = item == accent
                                Box(
                                    Modifier
                                        .size(if (on) 20.dp else 16.dp)
                                        .clip(CircleShape)
                                        .background(item.accent)
                                        .border(2.dp, if (on) InkLight else Color.Transparent, CircleShape)
                                        .clickable { onSelectAccent(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = MutedGrey,
        fontSize = 8.sp,
        letterSpacing = 1.6.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace
    )
}

/** Slim vertical tab that lives on the screen edge while a game is running. */
@Composable
private fun EdgeTab(
    accent: Color,
    hz: Int,
    temp: String,
    tempColor: Color,
    cpu: Int?,
    onClick: () -> Unit
) {
    MechaFrame(
        accentColor = accent,
        bgColor = GlassPanel,
        cutDp = 8.dp,
        modifier = Modifier.clickable { onClick() }
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PulsingDot(accent, size = 6.dp)
            TabStat("$hz", "HZ", InkLight)
            TabStat(temp, "°C", tempColor)
            TabStat(cpu?.let { "$it" } ?: "--", "CPU", accent)
        }
    }
}

@Composable
private fun TabStat(value: String, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
        Text(unit, color = MutedGrey, fontSize = 7.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}
