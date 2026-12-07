package com.joebuildsthings.gamedeck.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.state.DetectionStatus
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.ui.components.Hairline
import com.joebuildsthings.gamedeck.ui.components.ListRow
import com.joebuildsthings.gamedeck.ui.components.Panel
import com.joebuildsthings.gamedeck.ui.components.SectionLabel
import com.joebuildsthings.gamedeck.ui.components.SegmentedControl
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.Ok
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn

data class ToolboxState(
    val autoSidebar: Boolean,
    val serviceRunning: Boolean,
    val detection: DetectionStatus,
    val overlayAllowed: Boolean,
    val usageAllowed: Boolean,
    val focusAllowed: Boolean,
    val writeSettingsAllowed: Boolean,
    val shell: ShellState,
    val notificationsAllowed: Boolean,
    val batteryExempt: Boolean,
    val handleLeft: Boolean,
    val version: String
)

class ToolboxActions(
    val onToggleAutoSidebar: () -> Unit,
    val onOverlay: () -> Unit,
    val onUsage: () -> Unit,
    val onFocus: () -> Unit,
    val onWriteSettings: () -> Unit,
    val onShell: () -> Unit,
    val onNotifications: () -> Unit,
    val onBattery: () -> Unit,
    val onBackground: () -> Unit,
    val onHandleSide: (Boolean) -> Unit,
    val onSource: () -> Unit
)

@Composable
fun ToolboxScreen(state: ToolboxState, actions: ToolboxActions) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel("Game detection")
            Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                ToggleRow("Auto sidebar", state.autoSidebar, actions.onToggleAutoSidebar)
                Hairline()
                ListRow("Overlay", allowed(state.overlayAllowed), valueColor = tone(state.overlayAllowed), onClick = actions.onOverlay)
                Hairline()
                ListRow("Usage access", allowed(state.usageAllowed), valueColor = tone(state.usageAllowed), onClick = actions.onUsage)
                Hairline()
                ListRow("Detector", if (state.serviceRunning && state.detection.watching) "Watching" else "Stopped",
                    valueColor = if (state.serviceRunning && state.detection.watching) Ok else Warn)
                Hairline()
                ListRow(
                    "App in front",
                    state.detection.frontPackage?.let { if (state.detection.frontIsGame) "$it · game" else it } ?: "None yet"
                )
            }
            SectionLabel("Handle position")
            SegmentedControl(
                options = listOf("Left edge", "Right edge"),
                selectedIndex = if (state.handleLeft) 0 else 1,
                onSelect = { actions.onHandleSide(it == 0) }
            )
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel("Game tools")
            Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                ListRow("Shizuku (FPS and Boost)", shellLabel(state.shell), valueColor = if (state.shell == ShellState.Ready) TextMid else Warn, onClick = actions.onShell)
                Hairline()
                ListRow("Do Not Disturb access", allowed(state.focusAllowed), valueColor = tone(state.focusAllowed), onClick = actions.onFocus)
                Hairline()
                ListRow("Modify system settings", allowed(state.writeSettingsAllowed), valueColor = tone(state.writeSettingsAllowed), onClick = actions.onWriteSettings)
            }
            SectionLabel("Keep it running")
            Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                ListRow("Battery optimization", if (state.batteryExempt) "Exempt" else "On", valueColor = if (state.batteryExempt) TextMid else Warn, onClick = actions.onBattery)
                Hairline()
                ListRow("Autostart and background", "Open", valueColor = BlueText, onClick = actions.onBackground)
                Hairline()
                ListRow("Notifications", allowed(state.notificationsAllowed), onClick = actions.onNotifications)
            }
            SectionLabel("About")
            Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                ListRow("Version", state.version)
                Hairline()
                ListRow("Source code", "GitHub", valueColor = BlueText, onClick = actions.onSource)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun allowed(ok: Boolean) = if (ok) "Allowed" else "Grant"
private fun tone(ok: Boolean): Color = if (ok) TextMid else Warn
private fun shellLabel(state: ShellState) = when (state) {
    ShellState.Ready -> "Ready"
    ShellState.NeedsPermission -> "Grant"
    ShellState.NotRunning -> "Start"
    ShellState.NotInstalled -> "Install"
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onToggle: () -> Unit) {
    val track by animateColorAsState(if (on) Signature else Carbon600, Motion.short(), label = "track")
    val knob by animateDpAsState(if (on) 20.dp else 0.dp, Motion.short(), label = "knob")
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = GameDeckTheme.type.bodyLarge, color = TextHigh, modifier = Modifier.weight(1f))
        Text(if (on) "On" else "Off", style = GameDeckTheme.type.labelMedium, color = if (on) Ok else TextMid)
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .width(44.dp)
                .height(24.dp)
                .clip(rememberCutCorner(12.dp))
                .background(track)
                .padding(2.dp)
        ) {
            // Read in the layout phase: the knob slides without recomposing the row.
            Box(Modifier.offset { IntOffset(knob.roundToPx(), 0) }.size(20.dp).clip(rememberCutCorner(5.dp)).background(Color.White))
        }
    }
}
