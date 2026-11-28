package com.joebuildsthings.gamedeck

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.ui.components.AnimatedValue
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.HeadroomBar
import com.joebuildsthings.gamedeck.ui.components.Readout
import com.joebuildsthings.gamedeck.ui.components.SegmentedControl
import com.joebuildsthings.gamedeck.ui.components.ToolButton
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.components.rememberChamfer
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn

private val HudSurface = Carbon800.copy(alpha = 0.94f)

/**
 * In game HUD. Collapsed it is a slim tab snapped to the screen edge; tapped, it opens a
 * side panel with readouts, sampling and tools. The window is WRAP_CONTENT, so the switch
 * fades and scales in the draw layer and the size snaps once instead of resizing per frame.
 */
@Composable
fun OverlayHud(
    onSelectProfile: (PerfProfile) -> Unit,
    onToggleCrosshair: (Boolean) -> Unit,
    onToggleDragLock: (Boolean) -> Unit,
    onResetPosition: () -> Unit,
    onClose: () -> Unit
) {
    val profile by GameDeckState.profile.collectAsState()
    val stats by TelemetryRepository.snapshot.collectAsState()
    val crosshairOn by GameDeckState.crosshairOn.collectAsState()
    val dragLocked by GameDeckState.dragLocked.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(Motion.medium()) + scaleIn(Motion.medium(), initialScale = 0.96f))
                .togetherWith(fadeOut(Motion.short()))
                .using(SizeTransform(clip = false) { _, _ -> snap() })
        },
        label = "hud"
    ) { open ->
        if (!open) {
            EdgeTab(
                hz = "${stats.displayHz}",
                temp = stats.formattedTempC,
                tempColor = headroomColor(stats.heatFraction).takeIf { stats.heatFraction >= 0.7f } ?: TextHigh,
                ghz = stats.cpuGhz,
                onClick = { expanded = true }
            )
        } else {
            Column(
                Modifier
                    .width(272.dp)
                    .clip(rememberChamfer(12.dp))
                    .background(HudSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("GameDeck", style = MaterialTheme.typography.titleMedium, color = TextHigh, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(rememberChamfer(6.dp))
                            .clickable { expanded = false },
                        contentAlignment = Alignment.Center
                    ) {
                        GlyphIcon(Glyph.Collapse, TextMid)
                    }
                }

                Row(Modifier.fillMaxWidth()) {
                    Readout("${stats.displayHz}", "Hz", "Refresh", Modifier.weight(1f), NumStyle.Medium)
                    Readout(stats.formattedTempC, "°C", "Battery", Modifier.weight(1f), NumStyle.Medium)
                }
                Row(Modifier.fillMaxWidth()) {
                    Readout(stats.cpuGhz ?: "N/A", if (stats.cpuGhz != null) "GHz" else "", "CPU clock", Modifier.weight(1f), NumStyle.Medium)
                    Readout("${stats.ramLoadPercent}", "%", "Memory", Modifier.weight(1f), NumStyle.Medium)
                }

                Column {
                    Row(Modifier.fillMaxWidth()) {
                        Text("Thermal", style = MaterialTheme.typography.labelSmall, color = TextLow, modifier = Modifier.weight(1f))
                        Text(
                            TelemetryMath.thermalLabel(stats.thermalStatus),
                            style = MaterialTheme.typography.labelSmall,
                            color = headroomColor(stats.heatFraction)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    HeadroomBar(stats.heatFraction)
                }

                SegmentedControl(
                    options = PerfProfile.entries.map { it.label },
                    selectedIndex = profile.ordinal,
                    onSelect = { onSelectProfile(PerfProfile.entries[it]) },
                    height = 38.dp
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolButton(Glyph.Reticle, "Reticle", crosshairOn, { onToggleCrosshair(!crosshairOn) }, Modifier.weight(1f))
                    ToolButton(Glyph.Lock, "Lock", dragLocked, { onToggleDragLock(!dragLocked) }, Modifier.weight(1f), tint = Warn)
                    ToolButton(Glyph.Reset, "Reset", false, onResetPosition, Modifier.weight(1f))
                    ToolButton(Glyph.Power, "Exit", false, onClose, Modifier.weight(1f), tint = Danger)
                }
            }
        }
    }
}

@Composable
private fun EdgeTab(hz: String, temp: String, tempColor: Color, ghz: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(rememberChamfer(8.dp))
            .background(HudSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TabStat(hz, "Hz", TextHigh)
        TabStat(temp, "°C", tempColor)
        TabStat(ghz ?: "N/A", if (ghz != null) "GHz" else "CPU", TextHigh)
    }
}

@Composable
private fun TabStat(value: String, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedValue(value, NumStyle.Small, color)
        Text(unit, style = MaterialTheme.typography.labelSmall, color = TextLow)
    }
}
