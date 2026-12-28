package com.joebuildsthings.gamedeck

import android.app.ActivityManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.core.detect.ForegroundTracker
import com.joebuildsthings.gamedeck.core.detect.GateChange
import com.joebuildsthings.gamedeck.core.detect.PlayTime
import com.joebuildsthings.gamedeck.core.detect.SessionGate
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.detect.WatchPace
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.frames.FpsMeter
import com.joebuildsthings.gamedeck.core.frames.FpsReading
import com.joebuildsthings.gamedeck.core.perf.BatterySaver
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
import com.joebuildsthings.gamedeck.core.sessions.SessionFormat
import com.joebuildsthings.gamedeck.core.sessions.SessionRecord
import com.joebuildsthings.gamedeck.core.sessions.SessionRecorder
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import com.joebuildsthings.gamedeck.core.telemetry.DeviceMonitor
import com.joebuildsthings.gamedeck.core.telemetry.DeviceReading
import com.joebuildsthings.gamedeck.core.tools.Stopwatch
import com.joebuildsthings.gamedeck.core.tune.GameTune
import com.joebuildsthings.gamedeck.core.tune.TuneResult
import com.joebuildsthings.gamedeck.core.tune.Tuner
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.overlay.OverlayWindows
import com.joebuildsthings.gamedeck.overlay.panel.BoostState
import com.joebuildsthings.gamedeck.overlay.panel.PanelListener
import com.joebuildsthings.gamedeck.overlay.panel.PanelRules
import com.joebuildsthings.gamedeck.overlay.panel.PanelState
import com.joebuildsthings.gamedeck.overlay.panel.PlayedRow
import com.joebuildsthings.gamedeck.overlay.panel.TuneAccess
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.widget.LastGameWidget
import kotlin.math.roundToInt

/**
 * Everything GameDeck runs while a game is open, in a process of its own (":overlay") that never
 * loads the lobby's Compose screens or coroutines.
 *
 * All decisions and windows live on the main thread. Everything that can block (asking Android which
 * app is in front, reading frame times, files, system settings, Shizuku) runs on one worker thread and hands
 * its answer back, so no state is ever shared between the two.
 */
class OverlayService : Service(), PanelListener {

    companion object {
        const val ACTION_START_AUTO = "com.joebuildsthings.gamedeck.START_AUTO"
        const val ACTION_SHOW = "com.joebuildsthings.gamedeck.SHOW"
        const val ACTION_STOP = "com.joebuildsthings.gamedeck.STOP"
        const val EXTRA_PACKAGE = "package"

        /** Private broadcast to the lobby, with [EXTRA_RUNNING]. */
        const val ACTION_STATE = "com.joebuildsthings.gamedeck.OVERLAY_STATE"
        const val EXTRA_RUNNING = "running"

        private const val TAG = "GameDeck"
        private const val PANEL_TICK_MS = 1_000L
        private const val PANEL_LOOK_MS = 3_000L
        private const val AFTER_HOME_MS = 700L
        /** Lets a game that was just opened reach the front before spare apps are closed. */
        private const val AFTER_LAUNCH_MS = 3_000L
        /** Shizuku's connection reaches a process a moment after it starts. */
        private const val SHELL_WAIT_MS = 2_000L
        private const val SETTLE_MS = 700L
        private const val MB = 1024 * 1024
        private const val PLAYED_ROWS = 6
    }

    /** One game being played. */
    private class Game(val packageName: String) {
        val startedAtMs = System.currentTimeMillis()
        /** Set once the worker has looked up the game's name. */
        var recorder: SessionRecorder? = null
        var fps: FpsReading? = null
        var label = ""
        var tune = GameTune()
        var tuning = false
        var boost = BoostState()
        var played: List<PlayedRow> = emptyList()
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var thread: HandlerThread
    private lateinit var worker: Handler
    private lateinit var windows: OverlayWindows
    private lateinit var monitor: DeviceMonitor
    private lateinit var meter: FpsMeter
    private lateinit var gate: SessionGate

    // Main thread state.
    private var game: Game? = null
    private var watching = false
    private var screenOn = true
    private var launchedAtMs: Long? = null
    private var focusOn = false
    private var brightnessOn = false
    private var reading = DeviceReading()
    private val stopwatch = Stopwatch()
    private var stopped = false

    // Worker thread state.
    private var tracker: ForegroundTracker? = null
    private var lastFront: String? = null
    private var lastFrontIsGame = false

    private val lookTask = Runnable { guarded("look") { look() } }
    private val panelTask = Runnable { guarded("panel") { samplePanel() } }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = guarded("screen") {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    main.removeCallbacks(lookTask)
                    windows.closePanel()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    lookSoon(0L)
                }
                // The Home or Recents button: the player is probably leaving the game.
                else -> lookSoon(AFTER_HOME_MS)
            }
        }
    }

    // region lifecycle

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("GameDeckWatch", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        worker = Handler(thread.looper)
        windows = OverlayWindows(this, this, ::openPanel)
        monitor = DeviceMonitor(this)
        meter = FpsMeter(this)
        gate = SessionGate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            // Apps may no longer send this, but Android still sends it for Home and Recents.
            @Suppress("DEPRECATION")
            addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        work("recover") {
            attempt("recover focus") { FocusMode.recoverStale(this) }
            attempt("recover brightness") { BrightnessLock.recoverStale(this) }
            attempt("recover battery saver") { BatterySaver.recoverStale(this) }
            attempt("recover CPU") { releaseCpu() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // First, before anything that could take time or fail.
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            shutdown()
            return START_NOT_STICKY
        }
        stopped = false
        GameDeckNotifications.cancelResume(this)
        val launched = intent?.getStringExtra(EXTRA_PACKAGE)
        when {
            // Without usage access the lobby names the game, and it stays until the player hides it.
            intent?.action == ACTION_SHOW -> if (launched != null) {
                if (game != null) endGame()
                startGame(launched)
            }
            // A null intent is Android restarting the service after it closed it.
            GameDeckPrefs.isAutoDetect(this) -> {
                watching = true
                if (launched != null) launchedAtMs = SystemClock.elapsedRealtime()
            }
            else -> {
                shutdown()
                return START_NOT_STICKY
            }
        }
        lookSoon(0L)
        announce(true)
        return START_STICKY
    }

    private fun enterForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            GameDeckNotifications.SERVICE_ID,
            GameDeckNotifications.serviceNotification(this),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        true
    } catch (e: RuntimeException) {
        // ForegroundServiceStartNotAllowedException: Android wants the player to open the app first.
        CrashLog.record(this, "OverlayService.startForeground", e)
        GameDeckNotifications.showResume(this)
        false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        guarded("rotation") {
            windows.onScreenChanged()
            // Entering or leaving a landscape game turns the screen, so look at once.
            lookSoon(0L)
        }
    }

    private fun shutdown() {
        stopped = true
        watching = false
        main.removeCallbacksAndMessages(null)
        endGame()
        announce(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopped = true
        main.removeCallbacksAndMessages(null)
        unregisterReceiver(screenReceiver)
        endGame()
        announce(false)
        // Lets the saves and restores queued above finish first.
        thread.quitSafely()
        super.onDestroy()
    }

    private fun announce(running: Boolean) {
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName).putExtra(EXTRA_RUNNING, running))
    }

    // endregion

    // region watching

    private fun lookSoon(delayMs: Long) {
        main.removeCallbacks(lookTask)
        if (!stopped && screenOn && (watching || game != null)) main.postDelayed(lookTask, delayMs)
    }

    /** One look: which app is in front, and one sample for the session report. */
    private fun look() {
        val current = game
        val watch = watching
        // The open panel reads frame times itself, every second.
        val measure = current != null && !windows.isPanelOpen
        work("watch", onFailure = {
            back("watch recovery") {
                lookSoon(if (windows.isPanelOpen) PANEL_LOOK_MS else WatchPace.IDLE_MS)
            }
        }) {
            val front = if (watch && UsageAccess.isGranted(this)) findFront() else null
            val isGame = front != null && lastFrontIsGame
            val fps = if (measure && current != null) meter.read(current.packageName) else null
            back("front") {
                try {
                    if (measure && current === game) sample(monitor.latest, fps)
                    if (front != null) onFront(front, isGame)
                } finally {
                    val sinceLaunch = launchedAtMs?.let { SystemClock.elapsedRealtime() - it }
                    // Keep the watcher alive even when processing one foreground change fails.
                    val pace = WatchPace.next(game != null, gate.isUnsure, sinceLaunch)
                    lookSoon(if (windows.isPanelOpen) minOf(pace, PANEL_LOOK_MS) else pace)
                }
            }
        }
    }

    /** Worker thread. Looks an app up only when it was not in front last time. */
    private fun findFront(): String? {
        val source = tracker ?: ForegroundTracker(this).also { tracker = it }
        val front = source.poll() ?: return null
        if (front != lastFront) {
            lastFront = front
            lastFrontIsGame = isGame(front)
        }
        return front
    }

    private fun isGame(target: String): Boolean {
        if (target in GameDeckPrefs.addedPackages(this)) return true
        if (target in GameDeckPrefs.hiddenPackages(this)) return false
        return infoOf(target)?.category == ApplicationInfo.CATEGORY_GAME
    }

    private fun infoOf(target: String): ApplicationInfo? = try {
        packageManager.getApplicationInfo(target, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun onFront(front: String, isGame: Boolean) {
        when (val change = gate.onFront(front, isGame, game?.packageName, SystemClock.elapsedRealtime())) {
            is GateChange.Start -> startGame(change.packageName)
            is GateChange.Switch -> {
                endGame()
                startGame(change.packageName)
            }
            GateChange.End -> endGame()
            GateChange.None -> Unit
        }
    }

    // endregion

    // region one game

    private fun startGame(target: String) {
        val started = Game(target)
        game = started
        launchedAtMs = null
        monitor.start { onDevice() }
        reading = monitor.latest
        windows.showTab()
        work("profile", onFailure = {
            attempt("profile focus rollback") { FocusMode.disable(this) }
            attempt("profile brightness rollback") { BrightnessLock.unlock(this) }
            attempt("profile battery rollback") { BatterySaver.release(this) }
            back("profile recovery") {
                if (game === started) {
                    focusOn = false
                    brightnessOn = false
                    windows.setReticle(false)
                    refreshPanel()
                }
            }
        }) {
            val label = infoOf(target)?.let { packageManager.getApplicationLabel(it).toString() } ?: target
            val profile = GameProfiles.get(this, target)
            val focus = profile.focus && FocusMode.enable(this)
            val brightness = profile.brightnessLock && BrightnessLock.lock(this)
            val tune = GameTune.decode(GameDeckPrefs.gameTune(this, target))
            val played = SessionStore.recent(this, target, PLAYED_ROWS).map(::playedRow)
            if (profile.boost) BatterySaver.holdOff(this)
            back("profile") {
                if (game !== started) return@back
                started.label = label
                started.tune = tune
                started.played = played
                if (profile.boost) boost(started, AFTER_LAUNCH_MS)
                started.recorder = SessionRecorder(target, label, started.startedAtMs)
                focusOn = focus
                brightnessOn = brightness
                windows.setReticle(profile.reticle)
                refreshPanel()
            }
        }
    }

    /** Takes the windows away first, then saves the report and puts every setting back. */
    private fun endGame() {
        val ended = game ?: return
        game = null
        main.removeCallbacks(panelTask)
        windows.removeAll()
        monitor.stop()
        focusOn = false
        brightnessOn = false
        val recorder = ended.recorder
        work("save") {
            // One failed restoration must not prevent the remaining device settings from being restored.
            attempt("restore focus") { FocusMode.disable(this) }
            attempt("restore brightness") { BrightnessLock.unlock(this) }
            attempt("restore battery saver") { BatterySaver.release(this) }
            attempt("restore CPU") { releaseCpu() }
            val record = recorder?.finish(System.currentTimeMillis())
            val saved = record != null && SessionStore.append(this, record)
            val summary = if (saved && record != null) SessionFormat.summary(record) else GameDeckPrefs.lastSummary(this)
            GameDeckPrefs.saveLastGame(this, ended.packageName, summary)
            LastGameWidget.update(this)
        }
    }

    private fun sample(device: DeviceReading, fps: FpsReading?) {
        game?.recorder?.add(
            nowMs = System.currentTimeMillis(),
            tempC = device.batteryTempC,
            battery = device.batteryPercent,
            throttling = device.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE,
            fps = fps?.fps,
            lowFps = fps?.lowFps
        )
    }

    // endregion

    // region panel

    private fun openPanel() = guarded("open") {
        if (game == null) return@guarded
        reading = monitor.latest.copy(cpuMhz = reading.cpuMhz, cpuClockPercent = reading.cpuClockPercent, ramPercent = reading.ramPercent)
        if (windows.openPanel(panelState())) {
            samplePanel()
            lookSoon(PANEL_LOOK_MS)
        }
    }

    /** Runs once a second while the panel is open, and never otherwise. */
    private fun samplePanel() {
        val current = game ?: return
        if (!windows.isPanelOpen) return
        work("sample", onFailure = {
            back("sample recovery") {
                if (game === current && windows.isPanelOpen) {
                    main.removeCallbacks(panelTask)
                    main.postDelayed(panelTask, PANEL_TICK_MS)
                }
            }
        }) {
            val device = monitor.readAll()
            val fps = meter.read(current.packageName)
            back("sample") {
                try {
                    if (game !== current) return@back
                    reading = device
                    current.fps = fps
                    sample(device, fps)
                    refreshPanel()
                } finally {
                    main.removeCallbacks(panelTask)
                    if (game === current && windows.isPanelOpen) main.postDelayed(panelTask, PANEL_TICK_MS)
                }
            }
        }
    }

    private fun onDevice() = guarded("device") {
        val now = monitor.latest
        reading = reading.copy(batteryPercent = now.batteryPercent, batteryTempC = now.batteryTempC, thermalStatus = now.thermalStatus)
        refreshPanel()
    }

    private fun refreshPanel() {
        if (windows.isPanelOpen) windows.updatePanel(panelState())
    }

    private fun panelState() = PanelState(
        name = game?.label.orEmpty(),
        clock = DateFormat.format("HH:mm", System.currentTimeMillis()).toString(),
        fpsAllowed = meter.isAllowed(),
        fps = game?.fps,
        device = reading,
        focus = focusOn,
        brightnessLock = brightnessOn,
        reticle = windows.isReticleOn,
        boost = game?.boost ?: BoostState(),
        timerMs = if (stopwatch.isUsed) stopwatch.elapsedMs(SystemClock.elapsedRealtime()) else null,
        tune = game?.tune ?: GameTune(),
        tuneAccess = if (!Tuner.isSupported) TuneAccess.Unsupported else if (game?.tuning == true) TuneAccess.Busy else TuneAccess.Ready,
        screenWidth = windows.screen.width(),
        screenHeight = windows.screen.height(),
        refreshHz = windows.refreshHz,
        played = game?.played.orEmpty()
    )

    private fun playedRow(record: SessionRecord) = PlayedRow(
        day = DateFormat.format("d MMM", record.startMs).toString(),
        time = PlayTime.format(record.durationMs),
        fps = record.reportedAvgFps?.roundToInt()?.toString() ?: "N/A",
        temp = "${record.peakTempC.roundToInt()}°C",
        hot = PanelRules.isHot(record.peakTempC)
    )

    // endregion

    // region boost and tuning

    /** Closes spare apps and, with root, holds the CPU up. Battery saver is held separately. */
    private fun boost(target: Game, delayMs: Long) {
        target.boost = BoostState(busy = true)
        refreshPanel()
        main.postDelayed({
            if (game === target && target.boost.busy) work("boost", onFailure = {
                // Boost can fail after changing CPU state; roll back any snapshot before the next game starts.
                attempt("boost battery rollback") { BatterySaver.release(this) }
                attempt("boost CPU rollback") { releaseCpu() }
                back("boost recovery") {
                    if (game === target) {
                        target.boost = BoostState()
                        refreshPanel()
                    }
                }
            }) {
                val ready = Shell.awaitReady(this, SHELL_WAIT_MS)
                val before = freeMemory()
                val closed = ready && Shell.closeSpareApps(this)
                val cpuHeld = ready && holdCpu()
                if (closed) SystemClock.sleep(SETTLE_MS)
                val freed = ((freeMemory() - before) / MB).toInt().coerceAtLeast(0)
                back("boost") { onBoosted(target, freed.takeIf { closed }, cpuHeld, ready) }
            }
        }, delayMs)
    }

    private fun freeMemory(): Long = ActivityManager.MemoryInfo().also {
        getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
    }.availMem

    /**
     * The snapshot is stored before anything changes, so a killed process can still put it back. One
     * that is already there is the player's own; a newer one would restore the boost.
     */
    private fun holdCpu(): Boolean {
        val saved = GameDeckPrefs.restoreCpu(this)
        val before = saved ?: Shell.cpuSnapshot(this) ?: return false
        if (saved == null && !GameDeckPrefs.saveRestoreCpu(this, before)) return false
        if (Shell.holdCpuAtTop(this, before)) return true
        if (saved == null) GameDeckPrefs.clearRestoreCpu(this)
        return false
    }

    /** Rooted phones only: elsewhere there is never anything to put back. The snapshot stays until it worked. */
    private fun releaseCpu() {
        val before = GameDeckPrefs.restoreCpu(this) ?: return
        if (Shell.awaitReady(this, SHELL_WAIT_MS) && Shell.restoreCpu(this, before)) GameDeckPrefs.clearRestoreCpu(this)
    }

    override fun onToggleBoost() = guarded("boost") {
        val current = game ?: return@guarded
        if (current.boost.busy) return@guarded
        val on = !current.boost.on
        if (on) boost(current, 0L) else current.boost = BoostState()
        refreshPanel()
        work("boost") {
            GameProfiles.update(this, current.packageName) { it.copy(boost = on) }
            if (on) BatterySaver.holdOff(this) else {
                BatterySaver.release(this)
                releaseCpu()
            }
        }
    }

    override fun onTune(tune: GameTune) = guarded("tune") {
        val current = game ?: return@guarded
        if (current.tuning || tune == current.tune) return@guarded
        current.tuning = true
        refreshPanel()
        work("tune", onFailure = {
            back("tune recovery") {
                if (game === current) {
                    current.tuning = false
                    refreshPanel()
                }
            }
        }) {
            val result = Tuner.apply(this, current.packageName, tune)
            // Read back from storage: only what Android confirmed is ever saved there.
            val now = Tuner.saved(this, current.packageName)
            back("tune") {
                current.tuning = false
                current.tune = now
                refreshPanel()
                // Stay in the panel; Shizuku status is already visible on the Boost / FPS controls.
                // Do not open the lobby from inside a game.
            }
        }
    }

    /** [freedMb] is null when nothing was closed. Boost is on only if some part of it really worked. */
    private fun onBoosted(target: Game, freedMb: Int?, cpuHeld: Boolean, ready: Boolean) {
        if (!target.boost.busy) return
        val saverHeld = GameDeckPrefs.restoreBatterySaver(this)
        // Stay in the panel. needsShizuku lights the control; never yank the player to the lobby.
        target.boost = BoostState(
            on = freedMb != null || saverHeld || cpuHeld,
            freedMb = freedMb,
            cpuHeld = cpuHeld,
            needsShizuku = !ready
        )
        if (game !== target) return
        refreshPanel()
    }

    // endregion

    // region tools

    override fun onClose() = guarded("close") {
        main.removeCallbacks(panelTask)
        windows.closePanel()
    }

    override fun onToggleFocus() = toggle(
        isOn = focusOn,
        enable = { FocusMode.enable(this) },
        disable = { FocusMode.disable(this) },
        apply = { focusOn = it },
        remember = { profile, on -> profile.copy(focus = on) },
        settings = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    )

    override fun onToggleBrightness() = toggle(
        isOn = brightnessOn,
        enable = { BrightnessLock.lock(this) },
        disable = { BrightnessLock.unlock(this) },
        apply = { brightnessOn = it },
        remember = { profile, on -> profile.copy(brightnessLock = on) },
        settings = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
    )

    override fun onToggleReticle() = guarded("reticle") {
        val target = game?.packageName ?: return@guarded
        windows.setReticle(!windows.isReticleOn)
        val on = windows.isReticleOn
        refreshPanel()
        work("reticle") { GameProfiles.update(this, target) { it.copy(reticle = on) } }
    }

    override fun onToggleTimer() = guarded("timer") {
        stopwatch.toggle(SystemClock.elapsedRealtime())
        refreshPanel()
    }

    override fun onResetTimer() = guarded("timer") {
        stopwatch.reset()
        refreshPanel()
    }

    override fun onOpenApp() = open(Intent(this, MainActivity::class.java))

    override fun onSetUpFps() = open(Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SETUP_FPS))

    override fun onHideForGame() = guarded("hide") {
        game?.let { gate.dismiss(it.packageName) }
        // Without watching there is nothing left to wait for.
        if (watching) endGame() else shutdown()
    }

    /** Changes a system setting on the worker, then remembers the choice for this game. */
    private fun toggle(
        isOn: Boolean,
        enable: () -> Boolean,
        disable: () -> Unit,
        apply: (Boolean) -> Unit,
        remember: (GameProfile, Boolean) -> GameProfile,
        settings: Intent
    ) {
        val current = game ?: return
        work("toggle", onFailure = {
            attempt("toggle rollback") { disable() }
            back("toggle recovery") {
                if (game === current) {
                    apply(false)
                    refreshPanel()
                }
            }
        }) {
            val on = if (isOn) {
                disable()
                false
            } else {
                enable()
            }
            val refused = !isOn && !on
            if (!refused) GameProfiles.update(this, current.packageName) { remember(it, on) }
            back("toggle") {
                if (game !== current) return@back
                apply(on)
                refreshPanel()
                if (refused) open(settings)
            }
        }
    }

    /** Apps with the overlay permission may open screens from the background. */
    private fun open(intent: Intent) = guarded("open screen") {
        onClose()
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not open ${intent.action}", e)
        }
    }

    // endregion

    // region threads

    /** Nothing that goes wrong in here may close the player's game tools: it is logged instead. */
    private inline fun guarded(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            CrashLog.record(this, "OverlayService.$name", e, notify = true)
        }
    }

    /** Executes on the worker and always runs the supplied rollback when a blocking operation fails. */
    private fun work(name: String, onFailure: (() -> Unit)? = null, block: () -> Unit) {
        worker.post {
            try {
                block()
            } catch (e: Exception) {
                CrashLog.record(this, "OverlayService.$name", e, notify = true)
                if (onFailure != null) {
                    try {
                        onFailure()
                    } catch (failure: Exception) {
                        CrashLog.record(this, "OverlayService.$name.recovery", failure, notify = true)
                    }
                }
            }
        }
    }

    /** Best-effort independent cleanup: one failed restoration must not block the others. */
    private inline fun attempt(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            CrashLog.record(this, "OverlayService.$name", e, notify = true)
        }
    }

    private fun back(name: String, block: () -> Unit) {
        main.post { if (!stopped) guarded(name, block) }
    }

    // endregion
}
