package com.joebuildsthings.gamedeck

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.joebuildsthings.gamedeck.core.state.GameDeckState
import com.joebuildsthings.gamedeck.core.state.HudAccent
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryMath
import com.joebuildsthings.gamedeck.core.telemetry.TelemetryRepository
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import com.joebuildsthings.gamedeck.ui.components.MechaFrame
import com.joebuildsthings.gamedeck.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class OverlayService : Service() {

    companion object {
        const val ACTION_START = "com.joebuildsthings.gamedeck.START"
        const val ACTION_STOP = "com.joebuildsthings.gamedeck.STOP"
        private const val CHANNEL_ID = "gamedeck_overlay"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "GameDeck"
        private const val POLL_INTERVAL_MS = 1500L
    }

    private var windowManager: WindowManager? = null
    private var overlayView: TouchInterceptor? = null
    private var crosshairView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollingJob: Job? = null
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> stopTelemetryLoop()
                Intent.ACTION_SCREEN_ON -> if (overlayView != null) startTelemetryLoop()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                try {
                    val notification = buildNotification()
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        } else {
                            0
                        }
                    )
                    if (!Settings.canDrawOverlays(this)) {
                        Log.w(TAG, "Overlay permission missing; aborting window attach.")
                        stopOverlayAndSelf()
                        return START_NOT_STICKY
                    }
                    if (overlayView == null) {
                        showOverlay()
                    }
                    if (overlayView != null) {
                        startTelemetryLoop()
                        GameDeckState.setOverlayRunning(true)
                    } else {
                        stopOverlayAndSelf()
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to start foreground overlay service.", t)
                    CrashLog.record(this, "OverlayService.onStartCommand", t)
                    stopOverlayAndSelf()
                }
            }
            ACTION_STOP -> stopOverlayAndSelf()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampOverlayIntoBounds(persist = false)
    }

    override fun onDestroy() {
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        stopTelemetryLoop()
        serviceScope.cancel()
        removeCrosshair()
        removeOverlay()
        GameDeckState.setOverlayRunning(false)
        super.onDestroy()
    }

    private fun startTelemetryLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = serviceScope.launch {
            while (isActive) {
                TelemetryRepository.sample(this@OverlayService)
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopTelemetryLoop() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun stopOverlayAndSelf() {
        stopTelemetryLoop()
        removeCrosshair()
        removeOverlay()
        GameDeckState.setOverlayRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun clampOverlayIntoBounds(persist: Boolean) {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val bounds = wm.currentWindowMetrics.bounds
        val widthEstimate = if (view.width > 0) view.width else 160
        val heightEstimate = if (view.height > 0) view.height else 64
        params.x = TelemetryMath.clampCoordinate(params.x, bounds.width(), widthEstimate)
        params.y = TelemetryMath.clampCoordinate(params.y, bounds.height(), heightEstimate)
        runCatching { wm.updateViewLayout(view, params) }
        if (persist) {
            GameDeckPrefs.saveOverlayPosition(this, params.x, params.y)
        }
    }

    private fun resetOverlayPosition() {
        val params = layoutParams ?: return
        params.x = GameDeckPrefs.DEFAULT_OVERLAY_X
        params.y = GameDeckPrefs.DEFAULT_OVERLAY_Y
        clampOverlayIntoBounds(persist = true)
    }

    private fun buildNotification(): Notification {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                enableVibration(false)
            }
            mgr.createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GameDeck HUD Active")
            .setContentText("Live device telemetry overlay running")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun showOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val bounds = wm.currentWindowMetrics.bounds
        val savedX = GameDeckPrefs.loadOverlayX(this)
        val savedY = GameDeckPrefs.loadOverlayY(this)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = TelemetryMath.clampCoordinate(savedX, bounds.width(), 160)
            y = TelemetryMath.clampCoordinate(savedY, bounds.height(), 64)
        }
        layoutParams = params

        val owner = OverlayLifecycleOwner()
        lifecycleOwner = owner

        val wrapper = TouchInterceptor(this).apply {
            dragLocked = GameDeckState.dragLocked.value
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                GameDeckTheme {
                    FloatingMechaHud(
                        onSelectAccent = { accent ->
                            GameDeckState.setAccent(this@OverlayService, accent)
                        },
                        onToggleCrosshair = { enabled ->
                            GameDeckState.setCrosshair(enabled)
                            if (enabled) showCrosshair() else removeCrosshair()
                        },
                        onToggleDragLock = { locked ->
                            GameDeckState.setDragLocked(this@OverlayService, locked)
                            wrapper.dragLocked = locked
                        },
                        onResetPosition = {
                            resetOverlayPosition()
                        },
                        onCloseHud = {
                            stopOverlayAndSelf()
                        }
                    )
                }
            }
        }

        wrapper.addView(composeView)

        var startX = 0
        var startY = 0
        wrapper.onDragStart = {
            startX = params.x
            startY = params.y
        }
        wrapper.onDragMove = { dx, dy ->
            val currentBounds = wm.currentWindowMetrics.bounds
            val widthEstimate = if (wrapper.width > 0) wrapper.width else 160
            val heightEstimate = if (wrapper.height > 0) wrapper.height else 64
            params.x = TelemetryMath.clampCoordinate(startX + dx, currentBounds.width(), widthEstimate)
            params.y = TelemetryMath.clampCoordinate(startY + dy, currentBounds.height(), heightEstimate)
            runCatching { wm.updateViewLayout(wrapper, params) }
        }
        wrapper.onDragEnd = {
            GameDeckPrefs.saveOverlayPosition(this@OverlayService, params.x, params.y)
        }

        owner.start()
        runCatching {
            wm.addView(wrapper, params)
            overlayView = wrapper
        }.onFailure { err ->
            Log.e(TAG, "WindowManager addView failed", err)
            CrashLog.record(this, "OverlayService.showOverlay.addView", err)
            owner.destroy()
            lifecycleOwner = null
        }
    }

    private fun showCrosshair() {
        if (crosshairView != null || !Settings.canDrawOverlays(this)) return
        val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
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
        }

        val reticle = object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(0, 240, 255)
                strokeWidth = 3.5f
                style = android.graphics.Paint.Style.STROKE
            }
            private val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(255, 30, 66)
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
        }
    }

    private fun removeCrosshair() {
        crosshairView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        crosshairView = null
        GameDeckState.setCrosshair(false)
    }

    private fun removeOverlay() {
        overlayView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        overlayView = null
        lifecycleOwner?.destroy()
        lifecycleOwner = null
    }
}

@Composable
fun FloatingMechaHud(
    onSelectAccent: (HudAccent) -> Unit,
    onToggleCrosshair: (Boolean) -> Unit,
    onToggleDragLock: (Boolean) -> Unit,
    onResetPosition: () -> Unit,
    onCloseHud: () -> Unit
) {
    val activeAccent by GameDeckState.accent.collectAsState()
    val stats by TelemetryRepository.snapshot.collectAsState()
    val crosshairOn by GameDeckState.crosshairOn.collectAsState()
    val dragLocked by GameDeckState.dragLocked.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    if (!expanded) {
        MechaFrame(
            accentColor = activeAccent.accent,
            bgColor = BgDark.copy(alpha = 0.94f),
            cutDp = 8.dp,
            modifier = Modifier.clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(activeAccent.accent)
                )
                Text(
                    text = "${stats.displayHz}HZ",
                    color = InkLight,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "|",
                    color = LineBright,
                    fontSize = 11.sp
                )
                Text(
                    text = "${stats.formattedTempC}°C",
                    color = activeAccent.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${stats.ramLoadPercent}%",
                    color = MutedGrey,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    } else {
        MechaFrame(
            accentColor = activeAccent.accent,
            bgColor = BgDark.copy(alpha = 0.96f),
            cutDp = 12.dp,
            modifier = Modifier.width(292.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .background(activeAccent.accent)
                        )
                        Text(
                            text = "GAMEDECK HUD",
                            color = activeAccent.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "[MIN]",
                            color = CyberCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable { expanded = false }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "[OFF]",
                            color = AccentRedBright,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable { onCloseHud() }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HudMiniMetric(
                        label = "DISP",
                        value = "${stats.displayHz}",
                        sub = "HZ",
                        accent = activeAccent.accent,
                        modifier = Modifier.weight(1f)
                    )
                    HudMiniMetric(
                        label = "CPU",
                        value = stats.cpuLoadPercent?.let { "$it%" } ?: "N/A",
                        sub = stats.cpuAvgMhz?.let { "${it}MHz" } ?: "LOCKED",
                        accent = activeAccent.accent,
                        modifier = Modifier.weight(1f)
                    )
                    HudMiniMetric(
                        label = "RAM",
                        value = "${stats.ramLoadPercent}%",
                        sub = "${stats.ramUsedGb}G",
                        accent = activeAccent.accent,
                        modifier = Modifier.weight(1f)
                    )
                    HudMiniMetric(
                        label = "TEMP",
                        value = "${stats.formattedTempC}°",
                        sub = "${stats.batteryPercent}%",
                        accent = WarnAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudAccent.entries.forEach { item ->
                        val isSelected = activeAccent == item
                        MechaFrame(
                            accentColor = if (isSelected) item.accent else LineDark,
                            bgColor = if (isSelected) item.dimBg else PanelDark,
                            cutDp = 6.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectAccent(item) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item.title,
                                    color = if (isSelected) item.accent else MutedGrey,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudTacticalToggle(
                        label = "RETICLE",
                        active = crosshairOn,
                        accent = CyberCyan,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggleCrosshair(!crosshairOn) }
                    )
                    HudTacticalToggle(
                        label = "LOCK POS",
                        active = dragLocked,
                        accent = WarnAmber,
                        modifier = Modifier.weight(1f),
                        onClick = { onToggleDragLock(!dragLocked) }
                    )
                    HudTacticalToggle(
                        label = "RESET POS",
                        active = false,
                        accent = SuccessGreen,
                        modifier = Modifier.weight(1f),
                        onClick = { onResetPosition() }
                    )
                }
            }
        }
    }
}

@Composable
private fun HudMiniMetric(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(PanelDark)
            .border(1.dp, LineDark)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = MutedGrey,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = value,
            color = InkLight,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = sub,
            color = accent,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun HudTacticalToggle(
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(if (active) accent.copy(alpha = 0.2f) else PanelDark)
            .border(1.dp, if (active) accent else LineDark)
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) accent else InkLight,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
