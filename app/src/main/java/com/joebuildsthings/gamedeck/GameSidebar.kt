package com.joebuildsthings.gamedeck

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.perf.Boost
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.perf.FpsReading
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.GameSession
import com.joebuildsthings.gamedeck.core.state.Stopwatch
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.ui.components.AppIcon
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.HeadroomBar
import com.joebuildsthings.gamedeck.ui.components.LineChart
import com.joebuildsthings.gamedeck.ui.components.RingGauge
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.ToolTile
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import kotlinx.coroutines.delay

class SidebarActions(
    val onClose: () -> Unit,
    val onPanelHidden: () -> Unit,
    val onToggleFocus: () -> Unit,
    val onToggleBoost: () -> Unit,
    val onToggleBrightness: () -> Unit,
    val onToggleCrosshair: () -> Unit,
    val onSwapSide: () -> Unit,
    val onExit: () -> Unit
)

private enum class SidebarSection { Stats, Tools }

/**
 * In game sidebar, composed only while it is open. The service adds a window that wraps this
 * one compact card, docked and vertically centred on the edge handle's side, so the game stays
 * visible and touchable beside it. A rail switches the card between stats and tools. When the
 * slide out finishes, the service removes the window and disposes this composition.
 */
@Composable
fun GameSidebar(
    session: GameSession?,
    panelOpen: Boolean,
    dockLeft: Boolean,
    fps: FpsReading?,
    fpsHistory: List<Float>,
    actions: SidebarActions
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = panelOpen

    LaunchedEffect(visibleState.isIdle, visibleState.currentState) {
        if (visibleState.isIdle && !visibleState.currentState) actions.onPanelHidden()
    }

    Box {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = slideInHorizontally(Motion.medium()) { if (dockLeft) -it else it } + fadeIn(Motion.short()),
            exit = slideOutHorizontally(Motion.medium()) { if (dockLeft) -it else it } + fadeOut(Motion.short())
        ) {
            SidebarCard(session, dockLeft, fps, fpsHistory, actions)
        }
    }
}

@Composable
private fun SidebarCard(
    session: GameSession?,
    dockLeft: Boolean,
    fps: FpsReading?,
    history: List<Float>,
    actions: SidebarActions
) {
    val config = LocalConfiguration.current
    val shape = rememberCutCorner(18.dp)
    var section by remember { mutableStateOf(SidebarSection.Stats) }

    Row(
        Modifier
            .width(minOf(420, config.screenWidthDp).dp)
            .heightIn(max = (config.screenHeightDp * 0.92f).dp)
            .clip(shape)
            .background(Carbon800.copy(alpha = 0.97f))
            .border(1.dp, Carbon600, shape)
            .drawBehind {
                // Lit edge on the side facing the game, just inside the hairline border.
                val inset = 2.dp.toPx()
                val x = if (dockLeft) size.width - inset else inset
                drawLine(
                    Brush.verticalGradient(listOf(Color.Transparent, Signature, Cyan, Signature, Color.Transparent)),
                    Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()
                )
            }
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.width(72.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RailItem(Glyph.Grid, "Stats", section == SidebarSection.Stats) { section = SidebarSection.Stats }
            RailItem(Glyph.Bolt, "Tools", section == SidebarSection.Tools) { section = SidebarSection.Tools }
        }
        Column(Modifier.weight(1f)) {
            SidebarHeader(session, fps, actions)
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                // Stats runs tighter so it fits a 360dp tall landscape screen.
                verticalArrangement = Arrangement.spacedBy(if (section == SidebarSection.Stats) 8.dp else 12.dp)
            ) {
                when (section) {
                    SidebarSection.Stats -> StatsSection(history, actions)
                    SidebarSection.Tools -> ToolsSection(actions)
                }
            }
        }
    }
}

@Composable
private fun RailItem(glyph: Glyph, label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Cyan else TextLow
    Column(
        Modifier
            .fillMaxWidth()
            .clip(rememberCutCorner(8.dp))
            .background(if (selected) BlueTint else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GlyphIcon(glyph, tint)
        Text(label, style = GameDeckTheme.type.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun SidebarHeader(session: GameSession?, fps: FpsReading?, actions: SidebarActions) {
    val shell by Shell.state.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(session?.icon, 32.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            session?.label ?: "GameDeck",
            style = GameDeckTheme.type.titleMedium,
            color = TextHigh,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (session != null) {
            Spacer(Modifier.width(8.dp))
            Text(PlayTime.clock(now - session.startedAtMs), style = NumStyle.Small, color = TextMid, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (shell == ShellState.Ready) "FPS ${fps?.fps?.toInt() ?: 0}" else "FPS N/A",
                style = NumStyle.Small,
                color = Cyan,
                maxLines = 1
            )
            if (shell == ShellState.Ready) {
                Text("1% low ${fps?.lowFps?.toInt() ?: 0}", style = GameDeckTheme.type.labelSmall, color = TextLow, maxLines = 1)
            }
        }
        Box(
            Modifier
                .size(36.dp)
                .clip(rememberCutCorner(8.dp))
                .clickable(role = Role.Button) { actions.onClose() }
                .semantics { contentDescription = "Close sidebar" },
            contentAlignment = Alignment.Center
        ) { GlyphIcon(Glyph.Close, TextMid) }
    }
}

@Composable
private fun StatsSection(history: List<Float>, actions: SidebarActions) {
    val stats by TelemetryRepository.snapshot.collectAsState()
    val shell by Shell.state.collectAsState()

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RingGauge((stats.cpuClockPercent ?: 0) / 100f, stats.cpuGhz ?: "N/A", "CPU GHz", diameter = 96.dp)
        RingGauge(stats.ramLoadPercent / 100f, "${stats.ramLoadPercent}%", "Memory", diameter = 96.dp)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RingGauge(stats.heatFraction, stats.formattedTempC, "Temp", color = headroomColor(stats.heatFraction), diameter = 48.dp)
        RingGauge(stats.batteryPercent / 100f, "${stats.batteryPercent}%", "Battery", color = if (stats.batteryPercent <= 15) Danger else Signature, diameter = 48.dp)
    }

    Column {
        Row(Modifier.fillMaxWidth()) {
            Text("Thermal", style = GameDeckTheme.type.labelMedium, color = TextLow, modifier = Modifier.weight(1f))
            Text(
                "${TelemetryMath.thermalLabel(stats.thermalStatus)} · ${stats.displayHz} Hz",
                style = GameDeckTheme.type.labelMedium,
                color = headroomColor(stats.heatFraction)
            )
        }
        Spacer(Modifier.height(8.dp))
        HeadroomBar(stats.heatFraction)
    }

    if (shell == ShellState.Ready) {
        LineChart(history, Modifier.fillMaxWidth().height(40.dp), minValue = 0f)
    } else {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(rememberCutCorner(8.dp))
                .background(Carbon700)
                .clickable(onClick = actions.onToggleBoost)
                .padding(12.dp)
        ) {
            Text("FPS needs Shizuku", style = GameDeckTheme.type.labelLarge, color = TextHigh)
            Text("Tap to set up", style = GameDeckTheme.type.labelSmall, color = Cyan)
        }
    }
}

@Composable
private fun ToolsSection(actions: SidebarActions) {
    val crosshair by GameDeckState.crosshairOn.collectAsState()
    val focus by FocusMode.active.collectAsState()
    val boost by Boost.active.collectAsState()
    val brightness by BrightnessLock.active.collectAsState()
    val shell by Shell.state.collectAsState()
    val stopwatchRunning by Stopwatch.running.collectAsState()
    var showTimer by remember { mutableStateOf(stopwatchRunning) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // The stopwatch shows whole seconds, so it ticks once a second and only while it runs.
    LaunchedEffect(showTimer, stopwatchRunning) {
        now = System.currentTimeMillis()
        while (showTimer && stopwatchRunning) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToolTile(Glyph.Bolt, "Boost", boost, actions.onToggleBoost, Modifier.weight(1f), locked = shell != ShellState.Ready)
        ToolTile(Glyph.Moon, "Focus", focus, actions.onToggleFocus, Modifier.weight(1f))
        ToolTile(Glyph.Sun, "Brightness", brightness, actions.onToggleBrightness, Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToolTile(Glyph.Reticle, "Reticle", crosshair, actions.onToggleCrosshair, Modifier.weight(1f))
        ToolTile(Glyph.Timer, "Timer", showTimer, { showTimer = !showTimer }, Modifier.weight(1f))
        ToolTile(Glyph.Swap, "Swap side", false, actions.onSwapSide, Modifier.weight(1f))
    }
    if (showTimer) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(rememberCutCorner(8.dp))
                .background(Carbon700)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(PlayTime.clock(Stopwatch.elapsedMs(now)), style = NumStyle.Medium, color = TextHigh, modifier = Modifier.weight(1f))
            Text(
                if (stopwatchRunning) "Pause" else "Start",
                style = GameDeckTheme.type.labelLarge,
                color = Cyan,
                modifier = Modifier.clickable { Stopwatch.toggle(System.currentTimeMillis()) }.padding(8.dp)
            )
            Text(
                "Reset",
                style = GameDeckTheme.type.labelLarge,
                color = Warn,
                modifier = Modifier.clickable { Stopwatch.reset() }.padding(8.dp)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToolTile(Glyph.Power, "Exit", false, actions.onExit, Modifier.weight(1f), tint = Danger)
        Spacer(Modifier.weight(2f))
    }
}
