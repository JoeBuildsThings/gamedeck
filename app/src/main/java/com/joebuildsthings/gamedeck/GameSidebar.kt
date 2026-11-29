package com.joebuildsthings.gamedeck

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.joebuildsthings.gamedeck.ui.components.ToolTile
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.theme.Carbon700
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Cyan
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.Mono
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import kotlinx.coroutines.delay
import kotlin.math.abs

class SidebarActions(
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
    val onPanelHidden: () -> Unit,
    val onDragHandle: (dy: Float) -> Unit,
    val onDragHandleEnd: () -> Unit,
    val onToggleFocus: () -> Unit,
    val onToggleBoost: () -> Unit,
    val onToggleBrightness: () -> Unit,
    val onToggleCrosshair: () -> Unit,
    val onSwapSide: () -> Unit,
    val onExit: () -> Unit
)

/**
 * In game sidebar. Collapsed, the window holds only a lit handle on the screen edge. Swiping
 * it inward (or tapping it) expands the window to full screen: the game dims and two panels
 * slide in, performance on the left and tools on the right. When the slide out finishes, the
 * service shrinks the window back to the handle.
 */
@Composable
fun GameSidebar(
    session: GameSession?,
    panelOpen: Boolean,
    onLeft: Boolean,
    fps: FpsReading?,
    fpsHistory: List<Float>,
    actions: SidebarActions
) {
    val leftState = remember { MutableTransitionState(false) }
    leftState.targetState = panelOpen

    LaunchedEffect(leftState.isIdle, leftState.currentState) {
        if (leftState.isIdle && !leftState.currentState) actions.onPanelHidden()
    }

    if (!leftState.currentState && !leftState.targetState) {
        EdgeHandle(session, onLeft, actions)
        return
    }

    val scrim by animateFloatAsState(if (panelOpen) 0.5f else 0f, Motion.medium(), label = "scrim")
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { actions.onClose() }
        )
        AnimatedVisibility(
            visibleState = leftState,
            enter = slideInHorizontally(Motion.medium()) { -it } + fadeIn(Motion.short()),
            exit = slideOutHorizontally(Motion.medium()) { -it } + fadeOut(Motion.short()),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            PerformancePanel(session, fps, fpsHistory, actions)
        }
        AnimatedVisibility(
            visible = panelOpen,
            enter = slideInHorizontally(Motion.medium()) { it } + fadeIn(Motion.short()),
            exit = slideOutHorizontally(Motion.medium()) { it } + fadeOut(Motion.short()),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            ToolsPanel(actions)
        }
    }
}

@Composable
private fun EdgeHandle(session: GameSession?, onLeft: Boolean, actions: SidebarActions) {
    val slop = with(LocalDensity.current) { 20.dp.toPx() }
    // Brief label when a game is detected, so the handle is noticed; then just the lit bar.
    var hint by remember(session?.packageName) { mutableStateOf(session != null) }
    LaunchedEffect(session?.packageName) {
        delay(3000)
        hint = false
    }
    Row(
        Modifier
            .pointerInput(onLeft) {
                var dx = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = { actions.onDragHandleEnd() }
                ) { change, drag ->
                    change.consume()
                    dx += drag.x
                    val inward = if (onLeft) dx > slop else dx < -slop
                    when {
                        inward -> {
                            dx = 0f
                            actions.onOpen()
                        }
                        abs(drag.y) > abs(drag.x) -> actions.onDragHandle(drag.y)
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { actions.onOpen() }) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bar = @Composable {
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .width(8.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(Signature, Cyan, Signature)))
            )
        }
        val label = @Composable {
            if (hint) {
                Text(
                    "GameDeck",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Carbon800.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            } else {
                Spacer(Modifier.width(16.dp))
            }
        }
        if (onLeft) {
            bar()
            label()
        } else {
            label()
            bar()
        }
    }
}

@Composable
private fun PanelColumn(fromLeft: Boolean, content: @Composable () -> Unit) {
    Column(
        Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(Carbon800.copy(alpha = 0.97f))
            .drawBehind {
                // Lit inner edge on the side facing the game.
                val x = if (fromLeft) size.width - 1.dp.toPx() else 0f
                drawLine(
                    Brush.verticalGradient(listOf(Color.Transparent, Signature, Cyan, Signature, Color.Transparent)),
                    Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()
                )
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) { content() }
}

@Composable
private fun PerformancePanel(session: GameSession?, fps: FpsReading?, history: List<Float>, actions: SidebarActions) {
    val stats by TelemetryRepository.snapshot.collectAsState()
    val shell by Shell.state.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }

    PanelColumn(fromLeft = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(session?.icon, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(session?.label ?: "GameDeck", style = MaterialTheme.typography.titleMedium, color = TextHigh, maxLines = 1)
                Text(
                    session?.let { "Session " + PlayTime.clock(now - it.startedAtMs) } ?: "",
                    style = NumStyle.Small,
                    color = TextMid
                )
            }
        }

        if (shell == ShellState.Ready) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    fps?.fps?.toInt()?.toString() ?: "0",
                    fontFamily = Mono,
                    fontSize = 52.sp,
                    lineHeight = 54.sp,
                    color = TextHigh
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text("FPS", style = MaterialTheme.typography.labelLarge, color = Cyan)
                    Text(
                        "1% low ${fps?.lowFps?.toInt() ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextLow
                    )
                }
            }
            LineChart(history, Modifier.fillMaxWidth().height(56.dp), minValue = 0f)
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Carbon700)
                    .clickable(onClick = actions.onToggleBoost)
                    .padding(12.dp)
            ) {
                Text("FPS needs Shizuku", style = MaterialTheme.typography.labelLarge, color = TextHigh)
                Text("Tap to set up", style = MaterialTheme.typography.labelSmall, color = Cyan)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            RingGauge((stats.cpuClockPercent ?: 0) / 100f, stats.cpuGhz ?: "N/A", "CPU GHz", diameter = 54.dp)
            RingGauge(stats.ramLoadPercent / 100f, "${stats.ramLoadPercent}%", "Memory", diameter = 54.dp)
            RingGauge(stats.heatFraction, stats.formattedTempC, "Temp", color = headroomColor(stats.heatFraction), diameter = 54.dp)
            RingGauge(stats.batteryPercent / 100f, "${stats.batteryPercent}%", "Battery", color = if (stats.batteryPercent <= 15) Danger else Signature, diameter = 54.dp)
        }

        Column {
            Row(Modifier.fillMaxWidth()) {
                Text("Thermal", style = MaterialTheme.typography.labelMedium, color = TextLow, modifier = Modifier.weight(1f))
                Text(
                    "${TelemetryMath.thermalLabel(stats.thermalStatus)} · ${stats.displayHz} Hz",
                    style = MaterialTheme.typography.labelMedium,
                    color = headroomColor(stats.heatFraction)
                )
            }
            Spacer(Modifier.height(8.dp))
            HeadroomBar(stats.heatFraction)
        }
    }
}

@Composable
private fun ToolsPanel(actions: SidebarActions) {
    val crosshair by GameDeckState.crosshairOn.collectAsState()
    val focus by FocusMode.active.collectAsState()
    val boost by Boost.active.collectAsState()
    val brightness by BrightnessLock.active.collectAsState()
    val shell by Shell.state.collectAsState()
    val stopwatchRunning by Stopwatch.running.collectAsState()
    var showTimer by remember { mutableStateOf(stopwatchRunning) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(showTimer) {
        while (showTimer) {
            now = System.currentTimeMillis()
            delay(100L)
        }
    }

    PanelColumn(fromLeft = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tools", style = MaterialTheme.typography.titleMedium, color = TextHigh, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).clickable { actions.onClose() },
                contentAlignment = Alignment.Center
            ) { GlyphIcon(Glyph.Close, TextMid) }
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(Carbon700)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(PlayTime.clock(Stopwatch.elapsedMs(now)), style = NumStyle.Medium, color = TextHigh, modifier = Modifier.weight(1f))
                Text(
                    if (stopwatchRunning) "Pause" else "Start",
                    style = MaterialTheme.typography.labelLarge,
                    color = Cyan,
                    modifier = Modifier.clickable { Stopwatch.toggle(System.currentTimeMillis()) }.padding(8.dp)
                )
                Text(
                    "Reset",
                    style = MaterialTheme.typography.labelLarge,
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
}
