package com.joebuildsthings.gamedeck

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.joebuildsthings.gamedeck.core.crash.ExitReasons
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.frames.FpsMeter
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.perf.BatterySaver
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
import com.joebuildsthings.gamedeck.core.recovery.Recovery
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMonitor
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.core.update.ReleaseInfo
import com.joebuildsthings.gamedeck.core.update.UpdateChecker
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.overlay.OverlayClient
import com.joebuildsthings.gamedeck.screens.Access
import com.joebuildsthings.gamedeck.screens.AccessActions
import com.joebuildsthings.gamedeck.screens.CrashDialog
import com.joebuildsthings.gamedeck.screens.Function
import com.joebuildsthings.gamedeck.screens.GameDeckApp
import com.joebuildsthings.gamedeck.screens.Place
import com.joebuildsthings.gamedeck.screens.Section
import com.joebuildsthings.gamedeck.screens.UpdateDialog
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.shell.ShellStatus
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCE_URL = "https://github.com/JoeBuildsThings/gamedeck"
private const val SHIZUKU_URL = "https://shizuku.rikka.app/download/"

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_PLAY = "com.joebuildsthings.gamedeck.PLAY"
        const val ACTION_SETUP_FPS = "com.joebuildsthings.gamedeck.SETUP_FPS"
        const val ACTION_OPEN_LOGS = "com.joebuildsthings.gamedeck.OPEN_LOGS"
        const val EXTRA_PACKAGE = "package"
        private const val TAG = "GameDeck"
    }

    /** Where the activity was asked to go from outside (the panel, an error notification). */
    val requested = MutableStateFlow<Place?>(null)
    /** Whether GameDeck watches for games. Stored; this copy only drives the screen. */
    val autoDetect = MutableStateFlow(false)
    private val monitor by lazy { DeviceMonitor(this) }
    val battery = MutableStateFlow(0)
    /** The whole reading, filled only while the console is on screen. */
    val console = MutableStateFlow(DeviceReading())
    /** True while Shizuku is giving GameDeck a lasting permission. */
    val granting = MutableStateFlow(false)
    /** A function waiting for its permission, and the game it belongs to. */
    private var pending: Pair<Function, String>? = null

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
                withContext(Dispatchers.IO) {
                    ShellStatus.connect(applicationContext)
                    ExitReasons.collect(applicationContext)
                }
                if (savedInstanceState == null) UpdateChecker.check(applicationContext)
            }
            false
        }
    }

    override fun onStart() {
        super.onStart()
        OverlayClient.connect(this)
        monitor.start { battery.value = it.batteryPercent }
        battery.value = monitor.latest.batteryPercent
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
            ACTION_SETUP_FPS -> requested.value = Place.Settings(Section.Permissions)
            ACTION_OPEN_LOGS -> openLogs()
        }
    }

    private suspend fun isPlayable(pkg: String): Boolean =
        pkg in GameLibrary.libraryPackages(this) && packageManager.getLaunchIntentForPackage(pkg) != null

    override fun onResume() {
        super.onResume()
        ShellStatus.refresh(this)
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
        if (Settings.canDrawOverlays(this)) OverlayClient.play(this, pkg)
        runCatching { packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } }
            .onFailure { err -> CrashLog.record(this, "MainActivity.launchGame", err) }
    }

    /** Walks the user through the two accesses detection needs, then switches it on. */
    fun toggleAutoDetect() {
        if (autoDetect.value) {
            setAutoDetect(false)
            GameDeckPrefs.setAutoDetectUserOff(this, true)
            OverlayClient.stop(this)
            return
        }
        GameDeckPrefs.setAutoDetectUserOff(this, false)
        when {
            !Settings.canDrawOverlays(this) -> openSettings(overlayIntent())
            !UsageAccess.isGranted(this) -> openSettings(usageAccessIntent())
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

    /** Live FPS and battery saver. Needs Shizuku once; after that never again. */
    private fun allowExtras() {
        if (ShellStatus.state.value != ShellState.Ready) return setupShizuku()
        viaShizuku { withContext(Dispatchers.IO) { Shell.grantAccess(applicationContext) } }
    }

    /** One request at a time. The permissions are read again as soon as it ends. */
    private fun viaShizuku(work: suspend () -> Unit) {
        if (granting.value) return
        granting.value = true
        lifecycleScope.launch {
            try {
                work()
            } finally {
                granting.value = false
            }
        }
    }

    fun access(shell: ShellState) = Access(
        overlay = Settings.canDrawOverlays(this),
        usage = UsageAccess.isGranted(this),
        focus = FocusMode.hasAccess(this),
        writeSettings = BrightnessLock.canWrite(this),
        battery = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true,
        extras = FpsMeter.isAllowed(this) && BatterySaver.canChange(this),
        shell = shell
    )

    fun accessActions() = AccessActions(
        onOverlay = { openSettings(overlayIntent()) },
        onUsage = { openSettings(usageAccessIntent()) },
        onFocus = { openSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
        onWriteSettings = { openSettings(writeSettingsIntent()) },
        onBattery = ::allowBattery,
        onShizuku = ::setupShizuku,
        onExtras = ::allowExtras,
        onAppInfo = { openSettings(appDetailsIntent()) }
    )

    private fun isAllowed(function: Function, access: Access): Boolean = when (function) {
        Function.Boost -> access.shell == ShellState.Ready
        Function.Focus -> access.focus
        Function.Brightness -> access.writeSettings
        Function.Crosshair -> access.overlay
    }

    /** What would really happen if the game opened now. A function that lost its permission shows as off. */
    fun effective(profile: GameProfile, access: Access): GameProfile =
        Function.entries.filterNot { isAllowed(it, access) }.fold(profile) { p, f -> f.set(p, false) }

    /** True when [function] may be used. Otherwise opens the screen that allows it, and remembers the wish. */
    fun askFor(function: Function, packageName: String, access: Access): Boolean {
        if (isAllowed(function, access)) return true
        pending = function to packageName
        when (function) {
            Function.Boost -> setupShizuku()
            Function.Focus -> openSettings(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            Function.Brightness -> openSettings(writeSettingsIntent())
            Function.Crosshair -> openSettings(overlayIntent())
        }
        return false
    }

    /** Switches on what the player asked for before leaving to allow it. True when something changed. */
    fun applyPending(access: Access): Boolean {
        val (function, target) = pending ?: return false
        if (!isAllowed(function, access)) return false
        pending = null
        GameProfiles.update(this, target) { function.set(it, true) }
        return true
    }

    /** Reads clock and memory once a second for as long as the console is on screen. */
    suspend fun watchConsole() = repeatOnLifecycle(Lifecycle.State.RESUMED) {
        while (true) {
            console.value = withContext(Dispatchers.IO) { monitor.readAll() }
            delay(1_000L)
        }
    }

    fun openSource() = openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)))

    fun share(text: String) = openSettings(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))

    fun setupShizuku() {
        when (ShellStatus.state.value) {
            ShellState.Ready -> Unit
            ShellState.NeedsPermission -> Shell.requestPermission()
            ShellState.NotRunning -> packageManager.getLaunchIntentForPackage(Shell.SHIZUKU_PACKAGE)?.let { openSettings(it) }
            ShellState.NotInstalled -> openSettings(Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_URL)))
        }
    }

    private fun hasNoBatteryLimits(): Boolean =
        getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true

    /** With Shizuku the player's tap is all it takes. Without it Android asks its own question. */
    private fun allowBattery() {
        if (hasNoBatteryLimits()) return openSettings(appDetailsIntent())
        if (ShellStatus.state.value != ShellState.Ready) return askForBattery()
        viaShizuku {
            withContext(Dispatchers.IO) { Shell.liftBatteryLimits(applicationContext) }
            if (!hasNoBatteryLimits()) askForBattery()
        }
    }

    /** A yes or no about this one app, unlike the list of every app, which some phones open in the wrong place. */
    private fun askForBattery() {
        try {
            // Not allowed for most apps on the Play Store; a game overlay has to stay alive for a whole match.
            @SuppressLint("BatteryLife")
            val question = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            startActivity(question)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "This phone has no battery question", e)
            openSettings(appDetailsIntent())
        }
    }

    fun openLogs() {
        requested.value = Place.Settings(Section.Logs)
    }

    fun overlayIntent() = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
    /** Opens the usage-access list focused on this app when the ROM supports the package URI. */
    fun usageAccessIntent(): Intent {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        intent.data = Uri.fromParts("package", packageName, null)
        return intent
    }
    fun writeSettingsIntent() = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
    fun appDetailsIntent(pkg: String = packageName) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
}
