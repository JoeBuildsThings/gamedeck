package com.joebuildsthings.gamedeck

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.screens.GamesScreen
import com.joebuildsthings.gamedeck.screens.HomeScreen
import com.joebuildsthings.gamedeck.screens.SettingsScreen
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.components.NeonStrip
import com.joebuildsthings.gamedeck.ui.components.gamingBackdrop
import com.joebuildsthings.gamedeck.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        setContent {
            GameDeckTheme {
                val clipboard = LocalClipboardManager.current
                val crashText by CrashLog.latestCrash.collectAsState()
                var copied by remember(crashText) { mutableStateOf(false) }
                crashText?.let { text ->
                    AlertDialog(
                        onDismissRequest = { },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(text))
                                    copied = true
                                }
                            ) {
                                Text(
                                    if (copied) "Copied!" else "Copy Trace",
                                    fontFamily = FontFamily.Monospace,
                                    color = CyberCyan
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    CrashLog.clear(this@MainActivity)
                                }
                            ) {
                                Text(
                                    "Clear",
                                    fontFamily = FontFamily.Monospace,
                                    color = MutedGrey
                                )
                            }
                        },
                        title = {
                            Text(
                                "CRASH LOG INTERCEPTED",
                                fontFamily = FontFamily.Monospace,
                                color = AccentRed
                            )
                        },
                        text = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = text,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = InkLight
                                    )
                                }
                            }
                        },
                        containerColor = PanelDark
                    )
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    GameDeckApp(
                        onRequestOverlay = { requestOverlayPermission() },
                        onToggleOverlay = { enable -> toggleOverlay(enable) }
                    )
                }
            }
        }
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun toggleOverlay(enable: Boolean) {
        val intent = Intent(this, OverlayService::class.java)
        if (!enable) {
            stopService(intent)
            GameDeckState.setOverlayRunning(false)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission()
            return
        }
        intent.action = OverlayService.ACTION_START
        runCatching {
            ContextCompat.startForegroundService(this, intent)
        }.onFailure { err ->
            CrashLog.record(this, "MainActivity.toggleOverlay", err)
            GameDeckState.setOverlayRunning(false)
        }
    }
}

@Composable
fun GameDeckApp(
    onRequestOverlay: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activeAccent by GameDeckState.accent.collectAsState()
    val tabs = listOf("SPACE", "GAMES", "CONFIG")
    var current by remember { mutableIntStateOf(0) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .gamingBackdrop(activeAccent.accent)
            .windowInsetsPadding(WindowInsets.systemBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark.copy(alpha = 0.9f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(activeAccent.accent)
                )
                Text(
                    text = "GAMEDECK",
                    color = InkLight,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp
                )
            }
            Text(
                text = "v${BuildConfig.VERSION_NAME} // ${GameDeckState.profile.collectAsState().value.title}",
                color = MutedGrey,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        NeonStrip(activeAccent.accent)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (current) {
                0 -> HomeScreen(
                    onRequestOverlay = onRequestOverlay,
                    onToggleOverlay = onToggleOverlay
                )
                1 -> GamesScreen(onLaunchOverlayAndGame = { pkg ->
                    if (Settings.canDrawOverlays(context)) {
                        onToggleOverlay(true)
                    }
                    runCatching {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (launchIntent != null) {
                            context.startActivity(launchIntent)
                        }
                    }
                })
                2 -> SettingsScreen(onRequestOverlay = onRequestOverlay)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark.copy(alpha = 0.9f))
                .border(1.dp, LineDark)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { i, label ->
                val selected = current == i
                MechaFrame(
                    accentColor = if (selected) activeAccent.accent else LineDark,
                    bgColor = if (selected) activeAccent.dimBg else BgDark,
                    cutDp = 6.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { current = i }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = if (selected) activeAccent.accent else MutedGrey,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.2.sp
                        )
                    }
                }
            }
        }
    }
}
