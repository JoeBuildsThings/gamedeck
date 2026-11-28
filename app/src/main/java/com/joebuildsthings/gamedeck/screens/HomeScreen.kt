package com.joebuildsthings.gamedeck.screens

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.PerfProfile
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.ui.components.Hairline
import com.joebuildsthings.gamedeck.ui.components.HeadroomBar
import com.joebuildsthings.gamedeck.ui.components.ListRow
import com.joebuildsthings.gamedeck.ui.components.Panel
import com.joebuildsthings.gamedeck.ui.components.PrimaryButton
import com.joebuildsthings.gamedeck.ui.components.Readout
import com.joebuildsthings.gamedeck.ui.components.SectionLabel
import com.joebuildsthings.gamedeck.ui.components.SegmentedControl
import com.joebuildsthings.gamedeck.ui.components.StatusDot
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import kotlinx.coroutines.CancellationException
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

    val profile by GameDeckState.profile.collectAsState()
    val running by GameDeckState.overlayRunning.collectAsState()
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

    // While the overlay runs, its service owns sampling; this loop only covers the idle case.
    LaunchedEffect(running) {
        while (!running) {
            safeSample(context)
            delay(2000L)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(horizontal = 16.dp, vertical = 20.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("GameDeck", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            StatusDot(on = running)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (running) "Running" else "Off",
                style = MaterialTheme.typography.labelMedium,
                color = TextMid
            )
        }

        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                Readout("${stats.displayHz}", "Hz", "Refresh", Modifier.weight(1f))
                Readout(stats.formattedTempC, "°C", "Battery", Modifier.weight(1f))
                Readout("${stats.ramLoadPercent}", "%", "Memory", Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Thermal", style = MaterialTheme.typography.labelMedium, color = TextMid, modifier = Modifier.weight(1f))
                Text(
                    text = TelemetryMath.thermalLabel(stats.thermalStatus),
                    style = MaterialTheme.typography.labelMedium,
                    color = headroomColor(stats.heatFraction)
                )
            }
            Spacer(Modifier.height(8.dp))
            HeadroomBar(stats.heatFraction)
        }

        PrimaryButton(
            text = when {
                !hasPermission -> "Allow overlay"
                running -> "Stop overlay"
                else -> "Start overlay"
            },
            filled = !running,
            onClick = { if (!hasPermission) onRequestOverlay() else onToggleOverlay(!running) }
        )

        Spacer(Modifier.height(4.dp))
        SectionLabel("Sampling")
        SegmentedControl(
            options = PerfProfile.entries.map { it.label },
            selectedIndex = profile.ordinal,
            onSelect = { GameDeckState.setProfile(context, PerfProfile.entries[it]) }
        )

        Spacer(Modifier.height(4.dp))
        SectionLabel("Device")
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            ListRow("CPU clock", stats.cpuGhz?.let { "$it GHz" } ?: "Unavailable")
            Hairline()
            ListRow("Battery", "${stats.batteryPercent} %")
            Hairline()
            ListRow("Memory", "${stats.ramUsedGb} of ${stats.ramTotalGb} GB")
        }
    }
}

/** A failed sample keeps the last snapshot; telemetry must never crash the UI. */
private suspend fun safeSample(context: android.content.Context) {
    try {
        TelemetryRepository.sample(context)
    } catch (c: CancellationException) {
        throw c
    } catch (ignored: Throwable) {
        // keep last snapshot
    }
}
