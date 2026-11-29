package com.joebuildsthings.gamedeck

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.screens.AddGamesDialog
import com.joebuildsthings.gamedeck.screens.LobbyActions
import com.joebuildsthings.gamedeck.screens.LobbyScreen
import com.joebuildsthings.gamedeck.screens.ToolboxActions
import com.joebuildsthings.gamedeck.screens.ToolboxScreen
import com.joebuildsthings.gamedeck.screens.ToolboxState
import com.joebuildsthings.gamedeck.ui.components.AngledTabs
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.GlyphIcon
import com.joebuildsthings.gamedeck.ui.components.RingGauge
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.headroomColor
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.Barlow
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Carbon900
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Ok
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SOURCE_URL = "https://github.com/JoeBuildsThings/gamedeck"

class MainActivity : ComponentActivity() {

    private var pendingGame: String? = null

    // Asked once, the first time a game starts. The sidebar works either way: without it
    // Android still runs the service, it just hides the notification.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { continueLaunch() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            GameDeckTheme {
                CrashDialog()
                GameDeckApp(
                    host = this,
                    onStartGame = ::startGame
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Keep the detector alive whenever the user comes back, from the foreground.
        if (GameDeckPrefs.isAutoDetect(this) && Settings.canDrawOverlays(this) && UsageAccess.isGranted(this)) {
            commandService(OverlayService.ACTION_START_AUTO, null)
        }
    }

    fun commandService(action: String, pkg: String?) {
        val intent = Intent(this, OverlayService::class.java).setAction(action)
        if (pkg != null) intent.putExtra(OverlayService.EXTRA_PACKAGE, pkg)
        runCatching { ContextCompat.startForegroundService(this, intent) }
            .onFailure { err -> CrashLog.record(this, "MainActivity.startService", err) }
    }

    fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { err -> CrashLog.record(this, "MainActivity.openSettings", err) }
    }

    private fun startGame(pkg: String) {
        pendingGame = pkg
        val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            Settings.canDrawOverlays(this) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !GameDeckPrefs.wasNotificationPermissionAsked(this)
        if (needsAsk) {
            GameDeckPrefs.markNotificationPermissionAsked(this)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            continueLaunch()
        }
    }

    private fun continueLaunch() {
        val pkg = pendingGame ?: return
        pendingGame = null
        if (Settings.canDrawOverlays(this)) {
            val auto = GameDeckPrefs.isAutoDetect(this) && UsageAccess.isGranted(this)
            // With auto detection the service picks the game up itself; otherwise show it directly.
            commandService(if (auto) OverlayService.ACTION_START_AUTO else OverlayService.ACTION_SHOW, if (auto) null else pkg)
        }
        runCatching { packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } }
            .onFailure { err -> CrashLog.record(this, "MainActivity.launchGame", err) }
    }

    /** Turns auto detection on only once both special accesses are granted, asking for each in turn. */
    fun toggleAutoSidebar() {
        if (GameDeckState.autoDetect.value) {
            GameDeckState.setAutoDetect(this, false)
            commandService(OverlayService.ACTION_STOP, null)
            return
        }
        when {
            !Settings.canDrawOverlays(this) -> openSettings(overlayIntent())
            !UsageAccess.isGranted(this) -> openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            else -> {
                GameDeckState.setAutoDetect(this, true)
                commandService(OverlayService.ACTION_START_AUTO, null)
            }
        }
    }

    fun overlayIntent() = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
}

private enum class Tab(val label: String) { Lobby("Game Lobby"), Toolbox("Toolbox") }

@Composable
private fun GameDeckApp(host: MainActivity, onStartGame: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val games by GameLibrary.games.collectAsState()
    val loading by GameLibrary.loading.collectAsState()
    val autoDetect by GameDeckState.autoDetect.collectAsState()
    val handleLeft by GameDeckState.handleLeft.collectAsState()
    val profile by GameDeckState.profile.collectAsState()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var playTime by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableLifecycle(lifecycleOwner) { resumeTick++ }

    LaunchedEffect(resumeTick) {
        GameLibrary.refresh(context)
        playTime = PlayTime.lastWeek(context)
    }
    LaunchedEffect(Unit) {
        while (true) {
            try {
                TelemetryRepository.sample(context)
            } catch (c: CancellationException) {
                throw c
            } catch (ignored: Throwable) {
                // keep last snapshot
            }
            delay(2000L)
        }
    }

    // Recomputed whenever the user returns from a settings screen.
    val toolbox = remember(resumeTick, autoDetect, handleLeft, profile) {
        ToolboxState(
            autoSidebar = autoDetect,
            overlayAllowed = Settings.canDrawOverlays(context),
            usageAllowed = UsageAccess.isGranted(context),
            focusAllowed = FocusMode.hasAccess(context),
            notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            batteryExempt = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName),
            handleLeft = handleLeft,
            profile = profile,
            version = BuildConfig.VERSION_NAME
        )
    }
    val sidebarReady = autoDetect && toolbox.overlayAllowed && toolbox.usageAllowed

    Column(
        Modifier
            .fillMaxSize()
            .background(Carbon900)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Signature.copy(alpha = 0.16f), Color.Transparent), center, size.maxDimension * 0.55f))
            }
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        TopBar(sidebarReady = sidebarReady, onAdd = { showAdd = true }, onSettings = { tab = Tab.Toolbox.ordinal })

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (Tab.entries[tab]) {
                Tab.Lobby -> LobbyScreen(
                    games = games,
                    loading = loading,
                    playTime = playTime,
                    sidebarReady = sidebarReady,
                    actions = LobbyActions(
                        onStart = { pkg ->
                            if (!toolbox.overlayAllowed) host.openSettings(host.overlayIntent()) else onStartGame(pkg)
                        },
                        onAdd = { showAdd = true },
                        onRemove = { pkg -> scope.launch { GameLibrary.remove(context, pkg) } },
                        onAppInfo = { pkg ->
                            host.openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
                        }
                    )
                )
                Tab.Toolbox -> ToolboxScreen(
                    state = toolbox,
                    actions = ToolboxActions(
                        onToggleAutoSidebar = host::toggleAutoSidebar,
                        onOverlay = { host.openSettings(host.overlayIntent()) },
                        onUsage = { host.openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        onFocus = { host.openSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                        onNotifications = {
                            host.openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        },
                        onBattery = { host.openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                        onHandleSide = { GameDeckState.setHandleLeft(context, it) },
                        onProfile = { GameDeckState.setProfile(context, it) },
                        onSource = { host.openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) }
                    )
                )
            }
        }

        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
            AngledTabs(Tab.entries.map { it.label }, tab, onSelect = { tab = it })
        }
    }

    if (showAdd) {
        AddGamesDialog(
            onDismiss = { showAdd = false },
            onConfirm = { picked ->
                showAdd = false
                scope.launch { GameLibrary.add(context, picked) }
            }
        )
    }
}

@Composable
private fun DisposableLifecycle(owner: androidx.lifecycle.LifecycleOwner, onResume: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) onResume() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun TopBar(sidebarReady: Boolean, onAdd: () -> Unit, onSettings: () -> Unit) {
    val stats by TelemetryRepository.snapshot.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val clock = remember(now / 60_000) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }

    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("GAMEDECK", fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = 5.sp, color = TextHigh)
        Spacer(Modifier.width(16.dp))
        Text(clock, style = NumStyle.Small, color = TextMid)
        Spacer(Modifier.width(10.dp))
        Text("${stats.batteryPercent}%", style = NumStyle.Small, color = if (stats.batteryPercent <= 15) Danger else Ok)

        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RingGauge((stats.cpuClockPercent ?: 0) / 100f, stats.cpuGhz ?: "N/A", "CPU", diameter = 36.dp)
            RingGauge(stats.ramLoadPercent / 100f, "${stats.ramLoadPercent}", "RAM %", diameter = 36.dp)
            RingGauge(stats.heatFraction, stats.formattedTempC.substringBefore('.'), "Temp", color = headroomColor(stats.heatFraction), diameter = 36.dp)
            RingGauge(stats.displayHz / 144f, "${stats.displayHz}", "Hz", diameter = 36.dp)
        }
        Spacer(Modifier.weight(1f))

        val chipShape = rememberCutCorner(6.dp)
        Text(
            if (sidebarReady) "Auto sidebar on" else "Auto sidebar off",
            style = MaterialTheme.typography.labelMedium,
            color = if (sidebarReady) TextHigh else Warn,
            modifier = Modifier
                .clip(chipShape)
                .background(if (sidebarReady) BlueTint else Carbon800)
                .clickable(onClick = onSettings)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        )
        Spacer(Modifier.width(12.dp))
        TopIcon(Glyph.Plus, onAdd)
        Spacer(Modifier.width(8.dp))
        TopIcon(Glyph.Gear, onSettings)
    }
}

@Composable
private fun TopIcon(glyph: Glyph, onClick: () -> Unit) {
    val shape = rememberCutCorner(8.dp)
    Box(
        Modifier
            .size(40.dp)
            .glowBorder(Signature, shape, glow = 6.dp, intensity = 0.35f)
            .clip(shape)
            .background(Carbon800)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        GlyphIcon(glyph, TextHigh)
    }
}

@Composable
private fun CrashDialog() {
    val clipboard = LocalClipboardManager.current
    val crashText by CrashLog.latestCrash.collectAsState()
    var copied by remember(crashText) { mutableStateOf(false) }
    val text = crashText ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { },
        containerColor = Carbon800,
        title = { Text("Crash report", style = MaterialTheme.typography.titleMedium, color = TextHigh) },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(text, style = NumStyle.Small, color = TextLow)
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
