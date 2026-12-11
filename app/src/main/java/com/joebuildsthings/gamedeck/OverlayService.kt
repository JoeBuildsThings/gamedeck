package com.joebuildsthings.gamedeck

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joebuildsthings.gamedeck.core.detect.ForegroundTracker
import com.joebuildsthings.gamedeck.core.detect.GateChange
import com.joebuildsthings.gamedeck.core.detect.SessionGate
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.perf.Boost
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.perf.FpsMeter
import com.joebuildsthings.gamedeck.core.perf.FpsReading
import com.joebuildsthings.gamedeck.core.profiles.GameProfile
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
import com.joebuildsthings.gamedeck.core.recovery.Recovery
import com.joebuildsthings.gamedeck.core.sessions.SessionFormat
import com.joebuildsthings.gamedeck.core.sessions.SessionRecorder
import com.joebuildsthings.gamedeck.core.sessions.SessionStore
import com.joebuildsthings.gamedeck.core.state.DetectionStatus
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.GameSession
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.shell.Shell
import com.joebuildsthings.gamedeck.shell.ShellState
import com.joebuildsthings.gamedeck.ui.theme.GameDeckTheme
import com.joebuildsthings.gamedeck.widget.LastGameWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service behind the in game sidebar.
 *
 * Auto mode: polls the foreground app once a second through usage access. When a lobby game
 * comes to the front, the edge handle appears and that game's saved profile is applied; when
 * another app stays in front for a few seconds, every change is undone and the session is
 * saved. Manual mode: shows the sidebar for one game launched from the lobby when usage access
 * is not granted.
 *
 * While a game runs with the sidebar closed, the only window is [EdgeHandleView], a plain
 * View. The Compose panel, its lifecycle owner and the privileged Shizuku process exist only
 * while the sidebar is open, and telemetry drops to one cheap sample every five seconds.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_START_AUTO = "com.joebuildsthings.gamedeck.START_AUTO"
        const val ACTION_SHOW = "com.joebuildsthings.gamedeck.SHOW"
        const val ACTION_STOP = "com.joebuildsthings.gamedeck.STOP"
        const val EXTRA_PACKAGE = "package"
        private const val TAG = "GameDeck"
        private const val DETECT_INTERVAL_MS = 1000L
        private const val COLLAPSED_SAMPLE_MS = 5000L
        private const val LIBRARY_REFRESH_MS = 60_000L
        private const val FPS_HISTORY = 60
        private const val HANDLE_HEIGHT_DP = 96
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    // Without a handler, any exception in a loop below would kill the whole process.
    private val crashGuard = CoroutineExceptionHandler { _, err ->
        Log.e(TAG, "Overlay coroutine failed", err)
        CrashLog.record(this, "OverlayService.coroutine", err, notify = true)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashGuard)

    private var detectJob: Job? = null
    private var libraryJob: Job? = null
    private var sampleJob: Job? = null
    private var tracker: ForegroundTracker? = null
    private val gate by lazy { SessionGate(packageName) }
    private var libraryPackages: Set<String> = emptySet()
    private var libraryLoadedAt = 0L
    private var autoMode = false
    private var screenOn = true

    private var windowManager: WindowManager? = null
    private var handleView: EdgeHandleView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var panelView: ComposeView? = null
    private var panelOwner: OverlayLifecycleOwner? = null
    private var crosshairView: View? = null

    private val session = MutableStateFlow<GameSession?>(null)
    private val panelOpen = MutableStateFlow(false)
    private val fps = MutableStateFlow<FpsReading?>(null)
    private val fpsHistory = MutableStateFlow<List<Float>>(emptyList())
    private var recorder: SessionRecorder? = null
    private val fpsMeter = FpsMeter()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    stopSampling()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    if (session.value != null) startSampling()
                }
            }
        }
    }
    private var receiverRegistered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Recovery.restoreLocalSettings(this)
        windowManager = getSystemService(WindowManager::class.java)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this,
                GameDeckNotifications.SERVICE_ID,
                GameDeckNotifications.serviceNotification(this),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
            )
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not enter the foreground.", e)
            CrashLog.record(this, "OverlayService.startForeground", e, notify = true)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            shutdown()
            return START_NOT_STICKY
        }
        GameDeckNotifications.cancelResume(this)
        GameDeckState.setServiceRunning(true)
        Shell.refreshState()
        when (intent?.action) {
            ACTION_SHOW -> intent.getStringExtra(EXTRA_PACKAGE)?.let { startSession(it) }
            ACTION_STOP -> {
                shutdown()
                return START_NOT_STICKY
            }
            // Explicit auto start, or a sticky restart with a null intent.
            else -> if (GameDeckPrefs.isAutoDetect(this)) startDetection() else if (session.value == null) shutdown()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
        mainHandler.removeCallbacksAndMessages(null)
        // Normally shutdown() already ran; this covers the system stopping the service.
        if (session.value != null) finishSession()
        restoreSystem()
        removeCrosshair()
        removePanel()
        removeHandle()
        scope.cancel()
        GameDeckState.setServiceRunning(false)
        super.onDestroy()
    }

    // region detection

    private fun startDetection() {
        autoMode = true
        if (detectJob?.isActive == true) return
        tracker = ForegroundTracker(this)
        GameDeckState.setDetection(DetectionStatus(watching = true))
        // Membership reloads at once when games are added or removed in the lobby.
        libraryJob = scope.launch {
            GameLibrary.revision.collect {
                libraryPackages = GameLibrary.libraryPackages(this@OverlayService)
                libraryLoadedAt = SystemClock.elapsedRealtime()
            }
        }
        detectJob = scope.launch {
            while (isActive) {
                try {
                    tick()
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    Log.w(TAG, "Detection tick failed", e)
                }
                delay(DETECT_INTERVAL_MS)
            }
        }
    }

    private suspend fun tick() {
        if (!screenOn) return
        if (!UsageAccess.isGranted(this)) {
            GameDeckState.setDetection(DetectionStatus(watching = false))
            return
        }
        val now = SystemClock.elapsedRealtime()
        // Catches newly installed games, which the lobby revision does not cover.
        if (now - libraryLoadedAt > LIBRARY_REFRESH_MS) {
            libraryPackages = GameLibrary.libraryPackages(this)
            libraryLoadedAt = now
        }
        val front = withContext(Dispatchers.IO) { tracker?.poll() } ?: return
        val isGame = front in libraryPackages
        GameDeckState.setDetection(DetectionStatus(watching = true, frontPackage = front, frontIsGame = isGame))
        when (val change = gate.onFront(front, isGame, session.value?.packageName)) {
            is GateChange.Start -> startSession(change.packageName)
            is GateChange.Switch -> {
                endSession()
                startSession(change.packageName)
            }
            GateChange.End -> endSession()
            GateChange.None -> Unit
        }
    }

    // endregion

    // region session

    private fun startSession(packageName: String) {
        scope.launch {
            val started = System.currentTimeMillis()
            val game = GameLibrary.session(this@OverlayService, packageName, started)
            session.value = game
            recorder = SessionRecorder(game.packageName, game.label, started)
            fps.value = null
            fpsHistory.value = emptyList()
            showHandle()
            applyProfile(packageName)
            startSampling()
        }
    }

    private suspend fun applyProfile(packageName: String) {
        val profile = GameProfiles.get(this, packageName)
        if (profile.focus) FocusMode.enable(this)
        if (profile.brightnessLock) BrightnessLock.lock(this)
        if (profile.reticle) showCrosshair()
        if (profile.boost) Boost.apply(this, packageName)
    }

    /** Ends the current game: saves its report, undoes every change and removes the windows. */
    private fun endSession() {
        finishSession()
        restoreSystem()
        removeCrosshair()
        removePanel()
        removeHandle()
        // Manual sessions own the service; once their game ends there is nothing left to watch.
        if (!autoMode) shutdown()
    }

    /** Saves the session report. Runs outside the service's cancellation so it always lands. */
    private fun finishSession() {
        val ended = session.value ?: return
        val rec = recorder
        panelOpen.value = false
        session.value = null
        recorder = null
        stopSampling()
        if (rec == null) return
        scope.launch(NonCancellable) {
            val record = rec.finish(System.currentTimeMillis())
            if (record != null && SessionStore.append(this@OverlayService, record)) {
                GameDeckPrefs.saveLastGame(this@OverlayService, record.packageName, SessionFormat.summary(record))
            } else {
                GameDeckPrefs.saveLastGame(this@OverlayService, ended.packageName, GameDeckPrefs.lastSummary(this@OverlayService))
            }
            LastGameWidget.update(this@OverlayService)
        }
    }

    private fun exitForThisGame() {
        session.value?.packageName?.let { gate.dismiss(it) }
        endSession()
    }

    /**
     * Undoes every system change a session made. Safe to call more than once. Boost restores
     * on the service scope but outside its cancellation, so stopping the service cannot cut
     * a restore short, and Boost's mutex queues it ahead of any later apply.
     */
    private fun restoreSystem() {
        FocusMode.disable(this)
        BrightnessLock.unlock(this)
        scope.launch(NonCancellable) {
            Boost.restore(this@OverlayService)
            // The privileged process is only needed while the sidebar is open.
            if (!panelOpen.value) Shell.unbind()
        }
    }

    private fun shutdown() {
        detectJob?.cancel()
        detectJob = null
        libraryJob?.cancel()
        libraryJob = null
        autoMode = false
        if (session.value != null) finishSession()
        restoreSystem()
        removeCrosshair()
        removePanel()
        removeHandle()
        GameDeckState.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Open sidebar: a full sample every second, with live FPS. Closed: battery, temperature
     * and thermal status every five seconds for the session report, and no Shizuku calls.
     * Re-runs at once whenever the sidebar opens or closes.
     */
    private fun startSampling() {
        if (sampleJob?.isActive == true) return
        sampleJob = scope.launch {
            panelOpen.collectLatest { open ->
                while (isActive) {
                    try {
                        sampleOnce(open)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        Log.w(TAG, "Sample failed", e)
                    }
                    delay(if (open) GameDeckState.SAMPLE_MS else COLLAPSED_SAMPLE_MS)
                }
            }
        }
    }

    private suspend fun sampleOnce(open: Boolean) {
        val game = session.value ?: return
        val stats = TelemetryRepository.sample(this)
        val reading = if (open) fpsMeter.sample(game.packageName) else null
        if (open) {
            fps.value = reading
            if (reading != null) fpsHistory.value = (fpsHistory.value + reading.fps).takeLast(FPS_HISTORY)
        }
        recorder?.add(
            nowMs = System.currentTimeMillis(),
            tempC = stats.batteryTempC,
            battery = stats.batteryPercent,
            throttling = stats.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE,
            fps = reading?.fps,
            lowFps = reading?.lowFps
        )
    }

    private fun stopSampling() {
        sampleJob?.cancel()
        sampleJob = null
    }

    // endregion

    // region windows

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    /**
     * The sidebar window wraps its card and docks it to the handle's edge, vertically centred.
     * Touches outside it reach the game, and each one is also reported to it as ACTION_OUTSIDE.
     */
    private fun panelParams(left: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.CENTER_VERTICAL or (if (left) Gravity.START else Gravity.END)
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private val handleListener = object : EdgeHandleView.Listener {
        override fun onOpen() = openPanel()

        override fun onDrag(dy: Int) {
            val params = handleParams ?: return
            val view = handleView ?: return
            params.y = clampHandleY(params.y + dy)
            updateLayout(view, params)
        }

        override fun onDragEnd() {
            handleParams?.let { GameDeckPrefs.saveHandleY(this@OverlayService, it.y) }
        }
    }

    private fun showHandle() {
        if (handleView != null) return
        val wm = windowManager ?: return
        val left = GameDeckState.handleLeft.value
        val params = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or (if (left) Gravity.START else Gravity.END)
            y = clampHandleY(GameDeckPrefs.handleY(this@OverlayService))
        }
        val view = EdgeHandleView(this, left, handleListener)
        if (panelView != null) view.visibility = View.INVISIBLE
        try {
            wm.addView(view, params)
            handleView = view
            handleParams = params
        } catch (e: RuntimeException) {
            Log.e(TAG, "Edge handle addView failed", e)
            CrashLog.record(this, "OverlayService.showHandle", e, notify = true)
        }
    }

    private fun removeHandle() {
        handleView?.let { removeWindow(it) }
        handleView = null
        handleParams = null
    }

    /** Builds the Compose panel on demand; it is torn down again in [removePanel]. */
    @SuppressLint("ClickableViewAccessibility")
    private fun openPanel() {
        if (panelView != null || session.value == null) return
        val wm = windowManager ?: return
        val left = GameDeckState.handleLeft.value
        val owner = OverlayLifecycleOwner()
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                GameDeckTheme {
                    val current by session.collectAsState()
                    val open by panelOpen.collectAsState()
                    val reading by fps.collectAsState()
                    val history by fpsHistory.collectAsState()
                    GameSidebar(current, open, left, reading, history, sidebarActions)
                }
            }
            // A tap on the game closes the card; the window goes once the slide out ends.
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    panelOpen.value = false
                    true
                } else {
                    false
                }
            }
        }
        owner.start()
        try {
            wm.addView(view, panelParams(left))
            panelView = view
            panelOwner = owner
            handleView?.visibility = View.INVISIBLE
            panelOpen.value = true
        } catch (e: RuntimeException) {
            Log.e(TAG, "Sidebar addView failed", e)
            CrashLog.record(this, "OverlayService.openPanel", e, notify = true)
            owner.destroy()
        }
    }

    /** Called once the slide out animation has finished. */
    private fun removePanel() {
        panelOpen.value = false
        panelView?.let { removeWindow(it) }
        panelView = null
        panelOwner?.destroy()
        panelOwner = null
        handleView?.visibility = View.VISIBLE
        // FPS is read only while the panel is open; Boost settings persist without the process.
        scope.launch { Shell.unbind() }
    }

    private val sidebarActions = SidebarActions(
        onClose = { panelOpen.value = false },
        // Tearing the window down disposes this composition; never do that inside Compose's
        // own effect or click dispatch. Post it to the next main loop turn instead.
        onPanelHidden = { mainHandler.post { removePanel() } },
        onToggleFocus = ::toggleFocus,
        onToggleBoost = ::toggleBoost,
        onToggleBrightness = ::toggleBrightness,
        onToggleCrosshair = ::toggleCrosshair,
        onSwapSide = {
            GameDeckState.setHandleLeft(this, !GameDeckState.handleLeft.value)
            // Rebuild the handle on the new edge.
            removeHandle()
            showHandle()
            panelOpen.value = false
        },
        onExit = { mainHandler.post { exitForThisGame() } }
    )

    private fun clampHandleY(y: Int): Int {
        val height = windowManager?.currentWindowMetrics?.bounds?.height()
            ?: resources.displayMetrics.heightPixels
        val handle = (HANDLE_HEIGHT_DP * resources.displayMetrics.density).toInt()
        return TelemetryMath.clampCoordinate(y, height, handle)
    }

    private fun updateLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Window was already removed", e)
        }
    }

    private fun removeWindow(view: View) {
        try {
            windowManager?.removeView(view)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Window was already removed", e)
        }
    }

    // endregion

    // region tools

    private fun updateProfile(change: (GameProfile) -> GameProfile) {
        val pkg = session.value?.packageName ?: return
        GameProfiles.update(this, pkg, change)
    }

    /** Overlay apps may start activities from the background, so settings open directly. */
    private fun openFromOverlay(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not open ${intent.action}", e)
        }
        panelOpen.value = false
    }

    private fun toggleFocus() {
        if (FocusMode.active.value) {
            FocusMode.disable(this)
            updateProfile { it.copy(focus = false) }
        } else if (FocusMode.enable(this)) {
            updateProfile { it.copy(focus = true) }
        } else {
            openFromOverlay(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }

    private fun toggleBrightness() {
        if (BrightnessLock.active.value) {
            BrightnessLock.unlock(this)
            updateProfile { it.copy(brightnessLock = false) }
        } else if (BrightnessLock.lock(this)) {
            updateProfile { it.copy(brightnessLock = true) }
        } else {
            openFromOverlay(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun toggleBoost() {
        val pkg = session.value?.packageName ?: return
        if (Shell.state.value != ShellState.Ready) {
            openFromOverlay(Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SETUP_SHIZUKU))
            return
        }
        scope.launch {
            if (Boost.active.value) {
                Boost.restore(this@OverlayService)
                updateProfile { it.copy(boost = false) }
            } else if (Boost.apply(this@OverlayService, pkg)) {
                updateProfile { it.copy(boost = true) }
            }
        }
    }

    private fun toggleCrosshair() {
        if (crosshairView == null) {
            showCrosshair()
            updateProfile { it.copy(reticle = true) }
        } else {
            removeCrosshair()
            updateProfile { it.copy(reticle = false) }
        }
    }

    private fun showCrosshair() {
        if (crosshairView != null) return
        val wm = windowManager ?: return
        val sizePx = (28 * resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            // Android 12+ drops touches under an opaque overlay from another app. The reticle sits
            // exactly where players tap, so keep its window at or under the system limit.
            alpha = TelemetryMath.passThroughAlpha(maxObscuringOpacity())
        }
        val reticle = ReticleView(this)
        try {
            wm.addView(reticle, params)
            crosshairView = reticle
            GameDeckState.setCrosshair(true)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Reticle addView failed", e)
        }
    }

    private fun maxObscuringOpacity(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f
        } else {
            1f
        }

    private fun removeCrosshair() {
        crosshairView?.let { removeWindow(it) }
        crosshairView = null
        GameDeckState.setCrosshair(false)
    }

    // endregion
}
