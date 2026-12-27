package com.joebuildsthings.gamedeck

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.joebuildsthings.gamedeck.core.crash.ExitReasons
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.frames.FpsMeter
import com.joebuildsthings.gamedeck.core.games.AppEntry
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.recovery.Recovery
import com.joebuildsthings.gamedeck.core.sessions.SessionFormat
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMonitor
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.core.update.ReleaseInfo
import com.joebuildsthings.gamedeck.core.update.UpdateChecker
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.overlay.OverlayClient
import com.joebuildsthings.gamedeck.screens.AddGamesDialog
import com.joebuildsthings.gamedeck.screens.GameSettingsDialog
import com.joebuildsthings.gamedeck.screens.LobbyActions
import com.joebuildsthings.gamedeck.screens.LobbyScreen
import com.joebuildsthings.gamedeck.screens.LogsScreen
import com.joebuildsthings.gamedeck.screens.SessionsDialog
import com.joebuildsthings.gamedeck.screens.ToolboxActions
import com.joebuildsthings.gamedeck.screens.ToolboxScreen
import com.joebuildsthings.gamedeck.screens.ToolboxState
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.ui.components.AngledTabs
import com.joebuildsthings.gamedeck.ui.components.Glyph
import com.joebuildsthings.gamedeck.ui.components.SquareGlyphButton
import com.joebuildsthings.gamedeck.ui.components.Text
import com.joebuildsthings.gamedeck.ui.components.glowBorder
import com.joebuildsthings.gamedeck.ui.components.mechaBackdrop
import com.joebuildsthings.gamedeck.ui.components.rememberCutCorner
import com.joebuildsthings.gamedeck.ui.theme.Barlow
import com.joebuildsthings.gamedeck.ui.theme.BlueFill
import com.joebuildsthings.gamedeck.ui.theme.BlueText
import com.joebuildsthings.gamedeck.ui.theme.BlueTint
import com.joebuildsthings.gamedeck.ui.theme.Carbon800
import com.joebuildsthings.gamedeck.ui.theme.Danger
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.ui.theme.NumStyle
import com.joebuildsthings.gamedeck.ui.theme.Ok
import com.joebuildsthings.gamedeck.ui.theme.Signature
import com.joebuildsthings.gamedeck.ui.theme.TextHigh
import com.joebuildsthings.gamedeck.ui.theme.TextLow
import com.joebuildsthings.gamedeck.ui.theme.TextMid
import com.joebuildsthings.gamedeck.ui.theme.Warn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SOURCE_URL = "https://github.com/JoeBuildsThings/gamedeck"
private const val SHIZUKU_URL = "https://shizuku.rikka.app/download/"

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_PLAY = "com.joebuildsthings.gamedeck.PLAY"
        const val ACTION_GAME_SETTINGS = "com.joebuildsthings.gamedeck.GAME_SETTINGS"
        const val ACTION_SETUP_FPS = "com.joebuildsthings.gamedeck.SETUP_FPS"
        const val ACTION_OPEN_LOGS = "com.joebuildsthings.gamedeck.OPEN_LOGS"
        const val EXTRA_PACKAGE = "package"
        private const val TAG = "GameDeck"
    }

    private var pendingGame: String? = null
    /** Tab the activity was asked to open from outside (widget, sidebar, error notification). */
    val requestedTab = MutableStateFlow<Int?>(null)
    /** Game whose settings the in game panel asked for. */
    val requestedGame = MutableStateFlow<String?>(null)
    /** Whether GameDeck watches for games. Stored; this copy only drives the screen. */
    val autoDetect = MutableStateFlow(false)
    private val monitor by lazy { DeviceMonitor(this) }
    val device = MutableStateFlow(DeviceReading())

    // Asked once, the first time a game starts. Everything works either way: without it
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
                CrashDialog(host = this)
                UpdateDialog(host = this)
                GameDeckApp(host = this)
            }
        }
        // A recreated activity has already handled its launch intent.
        if (savedInstanceState == null) {
            handleIntent(intent)
        }
        // Everything that is not drawing waits until the first screen is up.
        Looper.myQueue().addIdleHandler {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { ExitReasons.collect(applicationContext) }
                if (savedInstanceState == null) UpdateChecker.check(applicationContext)
            }
            false
        }
    }

    override fun onStart() {
        super.onStart()
        OverlayClient.connect(this)
        monitor.start { device.value = it }
        device.value = monitor.latest
    }

    override fun onStop() {
        monitor.stop()
        OverlayClient.disconnect(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /**
     * This activity is exported, so any app can send it an intent. A request about a game is
     * honoured only for one in the player's library that can actually be launched.
     */
    private fun withLibraryGame(intent: Intent, block: (String) -> Unit) {
        val pkg = try {
            intent.getStringExtra(EXTRA_PACKAGE)
        } catch (e: RuntimeException) {
            // Malformed extras from another app fail to unparcel.
            Log.w(TAG, "Ignoring a request with unreadable extras", e)
            null
        } ?: return
        lifecycleScope.launch {
            if (isPlayable(pkg)) block(pkg) else Log.w(TAG, "Ignoring a request for a package outside the library")
        }
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_PLAY -> withLibraryGame(intent) { startGame(it) }
            ACTION_GAME_SETTINGS -> withLibraryGame(intent) {
                requestedTab.value = Tab.Lobby.ordinal
                requestedGame.value = it
            }
            ACTION_SETUP_FPS -> requestedTab.value = Tab.Toolbox.ordinal
            ACTION_OPEN_LOGS -> openLogs()
        }
    }

    private suspend fun isPlayable(pkg: String): Boolean =
        pkg in GameLibrary.libraryPackages(this) && packageManager.getLaunchIntentForPackage(pkg) != null

    override fun onResume() {
        super.onResume()
        Shell.refreshState()
        // Detection switches itself on once both accesses are granted, unless the user turned it off.
        val ready = Settings.canDrawOverlays(this) && UsageAccess.isGranted(this)
        if (ready && !GameDeckPrefs.isAutoDetectUserOff(this) && !GameDeckPrefs.isAutoDetect(this)) {
            GameDeckPrefs.setAutoDetect(this, true)
        }
        autoDetect.value = GameDeckPrefs.isAutoDetect(this)
        // After the first frame: starting a second process at the same time would slow it down.
        Looper.myQueue().addIdleHandler {
            when {
                !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> Unit
                ready && autoDetect.value -> OverlayClient.watch(this)
                // A closed overlay left Do Not Disturb or brightness changed: starting it puts them back.
                !OverlayClient.running.value && Recovery.hasLocalLeftovers(this) -> OverlayClient.stop(this)
            }
            false
        }
        lifecycleScope.launch(Dispatchers.IO) { CrashLog.refresh(applicationContext) }
    }

    fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { err -> CrashLog.record(this, "MainActivity.openSettings", err) }
    }

    fun openUpdate(info: ReleaseInfo) {
        val target = info.apkUrl ?: info.pageUrl
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
            .onFailure { err -> CrashLog.record(this, "MainActivity.openUpdate", err) }
    }

    fun startGame(pkg: String) {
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
        if (Settings.canDrawOverlays(this)) OverlayClient.play(this, pkg)
        runCatching { packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } }
            .onFailure { err -> CrashLog.record(this, "MainActivity.launchGame", err) }
    }

    /** Walks the user through the two accesses detection needs, then switches it on. */
    fun toggleAutoSidebar() {
        if (autoDetect.value) {
            setAutoDetect(false)
            GameDeckPrefs.setAutoDetectUserOff(this, true)
            OverlayClient.stop(this)
            return
        }
        GameDeckPrefs.setAutoDetectUserOff(this, false)
        when {
            !Settings.canDrawOverlays(this) -> openSettings(overlayIntent())
            !UsageAccess.isGranted(this) -> openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            else -> {
                setAutoDetect(true)
                OverlayClient.watch(this)
            }
        }
    }

    private fun setAutoDetect(on: Boolean) {
        GameDeckPrefs.setAutoDetect(this, on)
        autoDetect.value = on
    }

    /** Allows GameDeck to read frame times. Needs Shizuku once; after that never again. */
    fun allowFps(done: () -> Unit) {
        if (Shell.state.value != ShellState.Ready) return setupShizuku()
        lifecycleScope.launch {
            Shell.grantFrameAccess()
            done()
        }
    }

    fun setupShizuku() {
        when (Shell.state.value) {
            ShellState.Ready -> Unit
            ShellState.NeedsPermission -> Shell.requestPermission()
            ShellState.NotRunning -> packageManager.getLaunchIntentForPackage(Shell.SHIZUKU_PACKAGE)?.let { openSettings(it) }
            ShellState.NotInstalled -> openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_URL)))
        }
    }

    fun openLogs() {
        requestedTab.value = Tab.Logs.ordinal
    }

    fun overlayIntent() = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
    fun writeSettingsIntent() = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
    fun appDetailsIntent(pkg: String = packageName) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
}

private enum class Tab(val label: String, val glyph: Glyph) {
    Lobby("Game Lobby", Glyph.Home),
    Toolbox("Toolbox", Glyph.Grid),
    Logs("Logs", Glyph.Log)
}

@Composable
private fun GameDeckApp(host: MainActivity) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val games by GameLibrary.games.collectAsState()
    val loading by GameLibrary.loading.collectAsState()
    val autoDetect by host.autoDetect.collectAsState()
    var handleLeft by remember { mutableStateOf(GameDeckPrefs.isHandleLeft(context)) }
    val serviceRunning by OverlayClient.running.collectAsState()
    val requestedGame by host.requestedGame.collectAsState()
    val shell by Shell.state.collectAsState()
    val requestedTab by host.requestedTab.collectAsState()
    val errorCount by CrashLog.count.collectAsState()

    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var showSessions by remember { mutableStateOf(false) }
    var settingsFor by remember { mutableStateOf<AppEntry?>(null) }
    var playTime by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var lastSessions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var resumeTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(requestedTab) {
        requestedTab?.let {
            tab = it
            host.requestedTab.value = null
        }
    }

    DisposableLifecycle(lifecycleOwner) { resumeTick++ }

    LaunchedEffect(resumeTick) {
        GameLibrary.refresh(context)
        playTime = withContext(Dispatchers.IO) { PlayTime.lastWeek(context) }
        lastSessions = SessionStore.latest(context).mapValues { SessionFormat.summary(it.value) }
    }
    LaunchedEffect(requestedGame, games) {
        val wanted = requestedGame ?: return@LaunchedEffect
        games.firstOrNull { it.packageName == wanted }?.let {
            settingsFor = it
            host.requestedGame.value = null
        }
    }

    // Access checks are Binder calls; they run on resume and on real state changes only.
    val toolbox = remember(resumeTick, autoDetect, handleLeft, serviceRunning, shell) {
        ToolboxState(
            autoSidebar = autoDetect,
            serviceRunning = serviceRunning,
            fpsAllowed = FpsMeter.isAllowed(context),
            overlayAllowed = Settings.canDrawOverlays(context),
            usageAllowed = UsageAccess.isGranted(context),
            focusAllowed = FocusMode.hasAccess(context),
            writeSettingsAllowed = BrightnessLock.canWrite(context),
            shell = shell,
            notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            batteryExempt = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName),
            handleLeft = handleLeft,
            version = BuildConfig.VERSION_NAME
        )
    }
    val detectionReady = autoDetect && toolbox.overlayAllowed && toolbox.usageAllowed

    Column(
        Modifier
            .fillMaxSize()
            .mechaBackdrop()
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        TopBar(
            device = host.device,
            detectionReady = detectionReady,
            onSetupDetection = host::toggleAutoSidebar,
            onAdd = { showAdd = true },
            onToolbox = { tab = Tab.Toolbox.ordinal }
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (Tab.entries[tab]) {
                Tab.Lobby -> LobbyScreen(
                    games = games,
                    loading = loading,
                    playTime = playTime,
                    lastSessions = lastSessions,
                    actions = LobbyActions(
                        onStart = { pkg ->
                            if (!toolbox.overlayAllowed) host.openSettings(host.overlayIntent()) else host.startGame(pkg)
                        },
                        onAdd = { showAdd = true },
                        onGameSettings = { settingsFor = it }
                    )
                )
                Tab.Toolbox -> ToolboxScreen(
                    state = toolbox,
                    actions = ToolboxActions(
                        onToggleAutoSidebar = host::toggleAutoSidebar,
                        onOverlay = { host.openSettings(host.overlayIntent()) },
                        onUsage = { host.openSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        onFocus = { host.openSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                        onWriteSettings = { host.openSettings(host.writeSettingsIntent()) },
                        onShell = host::setupShizuku,
                        onNotifications = {
                            host.openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        },
                        onBattery = { host.openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                        onBackground = { host.openSettings(host.appDetailsIntent()) },
                        onFps = { host.allowFps { resumeTick++ } },
                        onHandleSide = {
                            GameDeckPrefs.setHandleLeft(context, it)
                            handleLeft = it
                        },
                        onSource = { host.openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) }
                    )
                )
                Tab.Logs -> LogsScreen()
            }
        }

        // Keep the centred tabs clear of the two 42dp buttons on the right (92dp with the gap).
        val tabWidth = ((LocalConfiguration.current.screenWidthDp - 244) / 3).coerceIn(112, 160).dp
        Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
            AngledTabs(
                labels = Tab.entries.map { it.label },
                glyphs = Tab.entries.map { it.glyph },
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.Center),
                badges = Tab.entries.map { if (it == Tab.Logs) errorCount else 0 },
                tabWidth = tabWidth
            )
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SquareGlyphButton(Glyph.History, "Session history", onClick = { showSessions = true }, size = 42.dp)
                SquareGlyphButton(Glyph.Bolt, "Set up Shizuku", onClick = host::setupShizuku, size = 42.dp, lit = if (shell == ShellState.Ready) 1f else 0.2f)
            }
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
    if (showSessions) SessionsDialog(onDismiss = { showSessions = false })
    settingsFor?.let { game ->
        GameSettingsDialog(
            game = game,
            canWriteSettings = toolbox.writeSettingsAllowed,
            focusAllowed = toolbox.focusAllowed,
            onNeedShizuku = host::setupShizuku,
            onNeedWriteSettings = { host.openSettings(host.writeSettingsIntent()) },
            onNeedFocusAccess = { host.openSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
            onAppInfo = { host.openSettings(host.appDetailsIntent(game.packageName)) },
            onRemove = {
                settingsFor = null
                scope.launch { GameLibrary.remove(context, game.packageName) }
            },
            onDismiss = { settingsFor = null }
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
private fun TopBar(device: StateFlow<DeviceReading>, detectionReady: Boolean, onSetupDetection: () -> Unit, onAdd: () -> Unit, onToolbox: () -> Unit) {
    val stats by device.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    val clock = remember(now / 60_000) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }

    Row(
        Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("GAMEDECK", fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = 6.sp, color = TextHigh)
        Spacer(Modifier.width(18.dp))
        Text(clock, style = NumStyle.Small, color = TextMid)
        Spacer(Modifier.width(10.dp))
        Text("${stats.batteryPercent}%", style = NumStyle.Small, color = if (stats.batteryPercent <= 15) Danger else Ok)
        Spacer(Modifier.width(10.dp))
        Text("${stats.batteryTempC}°C", style = NumStyle.Small, color = TextMid)

        Spacer(Modifier.weight(1f))
        if (!detectionReady) {
            Text(
                "Turn on game detection",
                style = GameDeckTheme.type.labelMedium,
                color = Warn,
                modifier = Modifier
                    .clip(rememberCutCorner(6.dp))
                    .background(Carbon800)
                    .clickable(onClick = onSetupDetection)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        } else {
            Text(
                "Game detection on",
                style = GameDeckTheme.type.labelMedium,
                color = TextHigh,
                modifier = Modifier
                    .clip(rememberCutCorner(6.dp))
                    .background(BlueTint)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        SquareGlyphButton(Glyph.Plus, "Add games", onClick = onAdd, size = 40.dp)
        Spacer(Modifier.width(8.dp))
        SquareGlyphButton(Glyph.Gear, "Toolbox", onClick = onToolbox, size = 40.dp)
    }
}

/** Shown on the launch after a crash, with the report ready to copy. Styled like the other dialogs. */
@Composable
private fun CrashDialog(host: MainActivity) {
    val clipboard = LocalClipboardManager.current
    val crashText by CrashLog.latestCrash.collectAsState()
    var copied by remember(crashText) { mutableStateOf(false) }
    val text = crashText ?: return
    // Logcat makes the dialog heavy; it stays in the Logs tab and in Copy.
    val shown = remember(text) { CrashLog.withoutLogcat(text) }
    val context = LocalContext.current
    Dialog(onDismissRequest = { }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = rememberCutCorner(18.dp)
        Column(
            Modifier
                .fillMaxWidth(0.7f)
                .glowBorder(Signature, shape, glow = 12.dp, intensity = 0.7f)
                .clip(shape)
                .background(Carbon800)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Crash report", style = GameDeckTheme.type.titleMedium, color = TextHigh)
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(shown, style = GameDeckTheme.type.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TextLow)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "Close",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextMid,
                    modifier = Modifier.clickable { CrashLog.markRead(context) }.padding(12.dp)
                )
                Text(
                    "View logs",
                    style = GameDeckTheme.type.labelLarge,
                    color = BlueText,
                    modifier = Modifier
                        .clickable {
                            CrashLog.markRead(context)
                            host.openLogs()
                        }
                        .padding(12.dp)
                )
                Text(
                    if (copied) "Copied" else "Copy",
                    style = GameDeckTheme.type.labelLarge,
                    color = BlueText,
                    modifier = Modifier
                        .clickable {
                            clipboard.setText(AnnotatedString(text))
                            copied = true
                        }
                        .padding(12.dp)
                )
            }
        }
    }
}

/** Offers a newer release. Waits for the crash report to be closed first. */
@Composable
private fun UpdateDialog(host: MainActivity) {
    val crashText by CrashLog.latestCrash.collectAsState()
    val release by UpdateChecker.available.collectAsState()
    var hiddenTag by remember { mutableStateOf<String?>(null) }
    val info: ReleaseInfo = release ?: return
    if (crashText != null || hiddenTag == info.tag) return
    val context = LocalContext.current
    Dialog(onDismissRequest = { hiddenTag = info.tag }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = rememberCutCorner(18.dp)
        val notes = info.notes.trim().take(600)
        Column(
            Modifier
                .fillMaxWidth(0.7f)
                .glowBorder(Signature, shape, glow = 12.dp, intensity = 0.7f)
                .clip(shape)
                .background(Carbon800)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Update available", style = GameDeckTheme.type.titleMedium, color = TextHigh)
            Text(
                "Version ${info.tag.removePrefix("v").removePrefix("V")} is out. You have ${BuildConfig.VERSION_NAME}.",
                style = GameDeckTheme.type.labelLarge,
                color = TextHigh
            )
            if (notes.isNotBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(notes, style = GameDeckTheme.type.labelSmall, color = TextMid)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Skip this version",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextLow,
                    modifier = Modifier.clickable { UpdateChecker.dismiss(context) }.padding(12.dp)
                )
                Text(
                    "Later",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextMid,
                    modifier = Modifier.clickable { hiddenTag = info.tag }.padding(12.dp)
                )
                Text(
                    "Download",
                    style = GameDeckTheme.type.labelLarge,
                    color = TextHigh,
                    modifier = Modifier
                        .clip(rememberCutCorner(6.dp))
                        .background(BlueFill)
                        .clickable {
                            host.openUpdate(info)
                            UpdateChecker.dismiss(context)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}
