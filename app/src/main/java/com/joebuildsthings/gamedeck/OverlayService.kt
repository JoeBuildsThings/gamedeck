package com.joebuildsthings.gamedeck

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joebuildsthings.gamedeck.core.detect.ForegroundTracker
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.core.focus.FocusMode
import com.joebuildsthings.gamedeck.core.games.GameLibrary
import com.joebuildsthings.gamedeck.core.perf.Boost
import com.joebuildsthings.gamedeck.core.perf.BrightnessLock
import com.joebuildsthings.gamedeck.core.perf.FpsMeter
import com.joebuildsthings.gamedeck.core.perf.FpsReading
import com.joebuildsthings.gamedeck.core.profiles.GameProfiles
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service behind the in game sidebar.
 *
 * Auto mode: polls the foreground app once a second through usage access. When a lobby game
 * comes to the front, the edge handle appears and that game's saved profile is applied; when
 * anything else comes to the front, every change is undone and the session is saved.
 * Manual mode: shows the sidebar for one game launched from the lobby when usage access is
 * not granted.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_START_AUTO = "com.joebuildsthings.gamedeck.START_AUTO"
        const val ACTION_SHOW = "com.joebuildsthings.gamedeck.SHOW"
        const val ACTION_STOP = "com.joebuildsthings.gamedeck.STOP"
        const val EXTRA_PACKAGE = "package"
        private const val CHANNEL_ID = "gamedeck_overlay"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "GameDeck"
        private const val DETECT_INTERVAL_MS = 1000L
        private const val LIBRARY_REFRESH_MS = 60_000L
        private const val FPS_HISTORY = 60
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    // Without a handler, any exception in a loop below would kill the whole process.
    private val crashGuard = CoroutineExceptionHandler { _, err ->
        Log.e(TAG, "Overlay coroutine failed", err)
        CrashLog.record(this, "OverlayService.coroutine", err)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashGuard)

    private var detectJob: Job? = null
    private var sampleJob: Job? = null
    private var tracker: ForegroundTracker? = null
    private var libraryPackages: Set<String> = emptySet()
    private var libraryLoadedAt = 0L
    private var autoMode = false
    private var screenOn = true
    /** A game the user closed the sidebar for; ignored until another app comes to the front. */
    private var dismissedPackage: String? = null

    private var windowManager: WindowManager? = null
    private var sidebarView: ComposeView? = null
    private var sidebarParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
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
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Could not enter the foreground.", t)
            CrashLog.record(this, "OverlayService.startForeground", t)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            shutdown()
            return START_NOT_STICKY
        }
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
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        mainHandler.removeCallbacksAndMessages(null)
        restoreSystem()
        removeCrosshair()
        removeSidebar()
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
        detectJob = scope.launch {
            while (isActive) {
                try {
                    tick()
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Log.w(TAG, "Detection tick failed", t)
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
        if (now - libraryLoadedAt > LIBRARY_REFRESH_MS) {
            libraryPackages = GameLibrary.libraryPackages(this)
            libraryLoadedAt = now
        }
        val front = withContext(Dispatchers.IO) { tracker?.poll() } ?: return
        val isGame = front in libraryPackages
        GameDeckState.setDetection(DetectionStatus(watching = true, frontPackage = front, frontIsGame = isGame))
        if (front != dismissedPackage) dismissedPackage = null
        val current = session.value?.packageName
        when {
            isGame && front != current && front != dismissedPackage -> {
                if (current != null) endSession(keepService = true)
                startSession(front)
            }
            !isGame && current != null && front != packageName -> endSession(keepService = true)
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
            ensureSidebar()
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

    private fun endSession(keepService: Boolean) {
        val ended = session.value
        val rec = recorder
        panelOpen.value = false
        session.value = null
        recorder = null
        stopSampling()
        restoreSystem()
        removeCrosshair()
        removeSidebar()
        if (ended != null && rec != null) {
            scope.launch(NonCancellable) {
                val record = rec.finish(System.currentTimeMillis())
                if (record != null) {
                    SessionStore.append(this@OverlayService, record)
                    GameDeckPrefs.saveLastGame(this@OverlayService, record.packageName, SessionFormat.summary(record))
                } else {
                    GameDeckPrefs.saveLastGame(this@OverlayService, ended.packageName, GameDeckPrefs.lastSummary(this@OverlayService))
                }
                LastGameWidget.update(this@OverlayService)
            }
        }
        // Manual sessions own the service; once their game ends there is nothing left to watch.
        if (!autoMode) shutdown()
    }

    private fun exitForThisGame() {
        dismissedPackage = session.value?.packageName
        endSession(keepService = true)
    }

    /** Undoes every system change a session made. Safe to call more than once. */
    private fun restoreSystem() {
        FocusMode.disable(this)
        BrightnessLock.unlock(this)
        if (Boost.active.value) {
            CoroutineScope(Dispatchers.IO).launch { runCatching { Boost.restore() } }
        }
    }

    private fun shutdown() {
        detectJob?.cancel()
        detectJob = null
        session.value = null
        stopSampling()
        restoreSystem()
        removeCrosshair()
        removeSidebar()
        GameDeckState.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startSampling() {
        if (sampleJob?.isActive == true) return
        sampleJob = scope.launch {
            while (isActive) {
                try {
                    sampleOnce()
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Log.w(TAG, "Sample failed", t)
                }
                delay(GameDeckState.SAMPLE_MS)
            }
        }
    }

    private suspend fun sampleOnce() {
        val game = session.value ?: return
        val stats = TelemetryRepository.sample(this)
        val reading = fpsMeter.sample(game.packageName)
        fps.value = reading
        if (reading != null) fpsHistory.value = (fpsHistory.value + reading.fps).takeLast(FPS_HISTORY)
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

    // region sidebar window

    private fun ensureSidebar() {
        if (sidebarView != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val params = baseParams().also { applyCollapsed(it) }

        val owner = OverlayLifecycleOwner()
        lifecycleOwner = owner
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                GameDeckTheme {
                    val current by session.collectAsState()
                    val open by panelOpen.collectAsState()
                    val left by GameDeckState.handleLeft.collectAsState()
                    val reading by fps.collectAsState()
                    val history by fpsHistory.collectAsState()
                    GameSidebar(current, open, left, reading, history, sidebarActions)
                }
            }
        }
        owner.start()
        runCatching {
            wm.addView(view, params)
            sidebarView = view
            sidebarParams = params
        }.onFailure { err ->
            Log.e(TAG, "Sidebar addView failed", err)
            CrashLog.record(this, "OverlayService.ensureSidebar", err)
            owner.destroy()
            lifecycleOwner = null
        }
    }

    private val sidebarActions = SidebarActions(
        onOpen = ::openPanel,
        onClose = { panelOpen.value = false },
        onPanelHidden = ::collapseWindow,
        onDragHandle = ::moveHandle,
        onDragHandleEnd = { sidebarParams?.let { GameDeckPrefs.saveHandleY(this, it.y) } },
        onToggleFocus = ::toggleFocus,
        onToggleBoost = ::toggleBoost,
        onToggleBrightness = ::toggleBrightness,
        onToggleCrosshair = ::toggleCrosshair,
        onSwapSide = {
            GameDeckState.setHandleLeft(this, !GameDeckState.handleLeft.value)
            panelOpen.value = false
        },
        // Tearing the window down disposes this composition; never do that inside Compose's
        // own click dispatch. Post it to the next main loop turn instead.
        onExit = { mainHandler.post { exitForThisGame() } }
    )

    private fun baseParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun applyCollapsed(params: WindowManager.LayoutParams) {
        val left = GameDeckState.handleLeft.value
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        params.gravity = Gravity.TOP or (if (left) Gravity.START else Gravity.END)
        params.x = 0
        params.y = clampHandleY(GameDeckPrefs.handleY(this))
    }

    private fun openPanel() {
        val params = sidebarParams ?: return
        val view = sidebarView ?: return
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 0
        runCatching { windowManager?.updateViewLayout(view, params) }
        panelOpen.value = true
    }

    private fun collapseWindow() {
        val params = sidebarParams ?: return
        val view = sidebarView ?: return
        applyCollapsed(params)
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun moveHandle(dy: Float) {
        val params = sidebarParams ?: return
        val view = sidebarView ?: return
        if (panelOpen.value) return
        params.y = clampHandleY(params.y + dy.toInt())
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun clampHandleY(y: Int): Int {
        val height = windowManager?.currentWindowMetrics?.bounds?.height()
            ?: resources.displayMetrics.heightPixels
        val handle = (96 * resources.displayMetrics.density).toInt()
        return TelemetryMath.clampCoordinate(y, height, handle)
    }

    private fun removeSidebar() {
        sidebarView?.let { view -> runCatching { windowManager?.removeView(view) } }
        sidebarView = null
        sidebarParams = null
        lifecycleOwner?.destroy()
        lifecycleOwner = null
    }

    // endregion

    // region tools

    private fun updateProfile(change: (com.joebuildsthings.gamedeck.core.profiles.GameProfile) -> com.joebuildsthings.gamedeck.core.profiles.GameProfile) {
        val pkg = session.value?.packageName ?: return
        GameProfiles.update(this, pkg, change)
    }

    /** Overlay apps may start activities from the background, so settings open directly. */
    private fun openFromOverlay(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
                Boost.restore()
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
        val wm = windowManager ?: getSystemService(WindowManager::class.java) ?: return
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
        val reticle = object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(53, 208, 255)
                strokeWidth = 3.5f
                style = android.graphics.Paint.Style.STROKE
            }
            private val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = android.graphics.Paint.Style.FILL
            }

            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                val cx = width / 2f
                val cy = height / 2f
                val gap = 5f
                val len = 11f
                canvas.drawLine(cx - len, cy, cx - gap, cy, paint)
                canvas.drawLine(cx + gap, cy, cx + len, cy, paint)
                canvas.drawLine(cx, cy - len, cx, cy - gap, paint)
                canvas.drawLine(cx, cy + gap, cx, cy + len, paint)
                canvas.drawCircle(cx, cy, 2.2f, dotPaint)
            }
        }
        runCatching {
            wm.addView(reticle, params)
            crosshairView = reticle
            GameDeckState.setCrosshair(true)
        }
    }

    private fun maxObscuringOpacity(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f
        } else {
            1f
        }

    private fun removeCrosshair() {
        crosshairView?.let { view -> runCatching { (windowManager ?: getSystemService(WindowManager::class.java))?.removeView(view) } }
        crosshairView = null
        GameDeckState.setCrosshair(false)
    }

    // endregion

    private fun buildNotification(): Notification {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr != null && mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.overlay_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    enableVibration(false)
                }
            )
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GameDeck")
            .setContentText("Watching for games")
            .setSmallIcon(R.drawable.ic_stat_gamedeck)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
