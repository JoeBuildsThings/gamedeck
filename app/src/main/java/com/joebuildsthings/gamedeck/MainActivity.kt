package com.joebuildsthings.gamedeck

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.screens.GamesScreen
import com.joebuildsthings.gamedeck.screens.HomeScreen
import com.joebuildsthings.gamedeck.screens.SettingsScreen
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.Carbon600
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Carbon900
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.Motion
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid

class MainActivity : ComponentActivity() {

    // Asked the first time the overlay starts, never on launch. The overlay starts either way:
    // without the permission Android still runs the service, it just hides the notification.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startOverlayService() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        setContent {
            GameDeckTheme {
                CrashDialog()
                GameDeckApp(
                    onRequestOverlay = ::requestOverlayPermission,
                    onToggleOverlay = ::toggleOverlay,
                    onLaunchGame = ::launchGame
                )
            }
        }
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun toggleOverlay(enable: Boolean) {
        if (!enable) {
            stopService(Intent(this, OverlayService::class.java))
            GameDeckState.setOverlayRunning(false)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission()
            return
        }
        val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !GameDeckPrefs.wasNotificationPermissionAsked(this)
        if (needsAsk) {
            GameDeckPrefs.markNotificationPermissionAsked(this)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startOverlayService()
        }
    }

    private fun startOverlayService() {
        val intent = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_START)
        runCatching {
            ContextCompat.startForegroundService(this, intent)
        }.onFailure { err ->
            CrashLog.record(this, "MainActivity.startOverlayService", err)
            GameDeckState.setOverlayRunning(false)
        }
    }

    private fun launchGame(packageName: String) {
        if (Settings.canDrawOverlays(this)) toggleOverlay(true)
        runCatching {
            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
        }.onFailure { err -> CrashLog.record(this, "MainActivity.launchGame", err) }
    }
}

private enum class Tab(val label: String) { Home("Home"), Games("Games"), Settings("Settings") }

@Composable
private fun GameDeckApp(
    onRequestOverlay: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onLaunchGame: (String) -> Unit,
) {
    var current by rememberSaveable { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Carbon900)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (Tab.entries[current]) {
                Tab.Home -> HomeScreen(onRequestOverlay = onRequestOverlay, onToggleOverlay = onToggleOverlay)
                Tab.Games -> GamesScreen(onLaunch = onLaunchGame)
                Tab.Settings -> SettingsScreen(onRequestOverlay = onRequestOverlay)
            }
        }
        BottomBar(selected = current, onSelect = { current = it })
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val tabs = Tab.entries
    val position by animateFloatAsState(selected.toFloat(), Motion.medium(), label = "tab")
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(Carbon800)
            .drawBehind {
                drawRect(Carbon600, size = Size(size.width, 1.dp.toPx()))
                val w = size.width / tabs.size
                val inset = w * 0.3f
                drawRect(Signature, Offset(position * w + inset, 0f), Size(w - inset * 2, 2.dp.toPx()))
            }
    ) {
        tabs.forEachIndexed { index, tab ->
            val color by animateColorAsState(if (index == selected) TextHigh else TextLow, Motion.short(), label = "tabText")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(tab.label, style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

@Composable
private fun CrashDialog() {
    val clipboard = LocalClipboardManager.current
    val crashText by CrashLog.latestCrash.collectAsState()
    var copied by remember(crashText) { mutableStateOf(false) }
    val text = crashText ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = { },
        containerColor = Carbon800,
        title = { Text("Crash report", style = MaterialTheme.typography.titleMedium, color = TextHigh) },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(text, style = NumStyle.Small, color = TextMid)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(text))
                copied = true
            }) {
                Text(if (copied) "Copied" else "Copy", style = MaterialTheme.typography.labelLarge, color = BlueText)
            }
        },
        dismissButton = {
            TextButton(onClick = { CrashLog.clear(context) }) {
                Text("Clear", style = MaterialTheme.typography.labelLarge, color = TextMid)
            }
        }
    )
}
