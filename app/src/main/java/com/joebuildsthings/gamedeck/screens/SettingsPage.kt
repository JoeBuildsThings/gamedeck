package com.joebuildsthings.gamedeck.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.ui.components.Choices
import com.joebuildsthings.gamedeck.ui.components.HexShape
import com.joebuildsthings.gamedeck.ui.components.ListRow
import com.joebuildsthings.gamedeck.ui.components.SmallButton
import com.joebuildsthings.gamedeck.ui.components.StateRow
import com.joebuildsthings.gamedeck.ui.components.SwitchRow
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.LocalTint
import com.joebuildsthings.gamedeck.ui.theme.Raised
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn

/** What Android has allowed so far. */
data class Access(
    val overlay: Boolean = false,
    val usage: Boolean = false,
    val focus: Boolean = false,
    val writeSettings: Boolean = false,
    val notifications: Boolean = false,
    val battery: Boolean = false,
    /** Live FPS and battery saver, both given once through Shizuku. */
    val extras: Boolean = false,
    val granting: Boolean = false,
    val shell: ShellState = ShellState.NotInstalled
) {
    /** The two GameDeck cannot work without. */
    val ready: Boolean get() = overlay && usage
}

class AccessActions(
    val onOverlay: () -> Unit,
    val onUsage: () -> Unit,
    val onFocus: () -> Unit,
    val onWriteSettings: () -> Unit,
    val onNotifications: () -> Unit,
    val onBattery: () -> Unit,
    val onShizuku: () -> Unit,
    val onExtras: () -> Unit,
    val onAppInfo: () -> Unit
)

enum class Section(val label: String) { Permissions("Permissions"), Panel("Game panel"), Logs("Logs"), About("About") }

@Composable
fun SettingsPage(
    section: Section,
    onSection: (Section) -> Unit,
    access: Access,
    actions: AccessActions,
    detecting: Boolean,
    onDetecting: () -> Unit,
    panelLeft: Boolean,
    onPanelLeft: (Boolean) -> Unit,
    errors: Int,
    version: String,
    onSource: () -> Unit,
    onBack: () -> Unit
) {
    Page("Settings", onBack) {
        Row(Modifier.fillMaxSize().padding(end = 20.dp)) {
            Column(Modifier.width(188.dp).padding(start = 12.dp, top = 4.dp)) {
                for (entry in Section.entries) {
                    val alert = when (entry) {
                        Section.Permissions -> !access.ready
                        Section.Logs -> errors > 0
                        else -> false
                    }
                    SectionTab(entry.label, entry == section, alert) { onSection(entry) }
                }
            }
            Spacer(Modifier.width(24.dp))
            if (section == Section.Logs) return@Page LogsPane(Modifier.weight(1f))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                when (section) {
                    Section.Permissions -> AccessList(access, actions)
                    Section.Panel -> {
                        SwitchRow("Open in games", detecting, onDetecting)
                        Spacer(Modifier.height(14.dp))
                        Choices("Side", listOf("Left", "Right"), if (panelLeft) 0 else 1, { onPanelLeft(it == 0) })
                    }
                    else -> {
                        ListRow("Version") { Text(version, color = TextLow) }
                        StateRow("Source code", true, "GitHub", "", onSource)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SectionTab(label: String, on: Boolean, alert: Boolean, onClick: () -> Unit) {
    val tint = LocalTint.current
    Row(
        Modifier.fillMaxWidth().height(46.dp).selectable(on, role = Role.Tab, onClick = onClick)
            .then(if (on) Modifier.background(Raised) else Modifier)
            .drawBehind { if (on) drawRect(tint.base, size = Size(3.dp.toPx(), size.height)) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = GameDeckTheme.type.row, color = if (on) androidx.compose.ui.graphics.Color.White else TextMid, modifier = Modifier.weight(1f))
        if (alert) Spacer(Modifier.size(9.dp, 10.dp).clip(HexShape).background(Warn))
    }
}

/** Every permission GameDeck asks for, the needed ones first. */
@Composable
fun AccessList(access: Access, actions: AccessActions) {
    val allowed = "Allowed"
    StateRow("Display over other apps", access.overlay, allowed, "Allow", actions.onOverlay)
    StateRow("Usage access", access.usage, allowed, "Allow", actions.onUsage)
    StateRow("Do Not Disturb access", access.focus, allowed, "Allow", actions.onFocus)
    StateRow("Modify system settings", access.writeSettings, allowed, "Allow", actions.onWriteSettings)
    StateRow("Notifications", access.notifications, allowed, "Allow", actions.onNotifications)
    StateRow("Unrestricted battery", access.battery, allowed, "Allow", actions.onBattery)
    StateRow(
        "Shizuku", access.shell == ShellState.Ready, "Running",
        when (access.shell) {
            ShellState.NotInstalled -> "Install"
            ShellState.NotRunning -> "Start"
            else -> "Allow"
        },
        actions.onShizuku
    )
    StateRow("Live FPS and battery saver", access.extras, allowed, if (access.granting) "Working" else "Allow", actions.onExtras)
    StateRow("App info", true, "Open", "", actions.onAppInfo)
}

/** The first thing a new player sees, until the two needed permissions are there. */
@Composable
fun WelcomePage(access: Access, actions: AccessActions, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Set up GameDeck", style = GameDeckTheme.type.title)
            SmallButton(if (access.ready) "Continue" else "Later", lit = access.ready, onClick = onDone)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) { AccessList(access, actions) }
    }
}
