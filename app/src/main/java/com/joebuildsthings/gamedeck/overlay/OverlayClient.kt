package com.joebuildsthings.gamedeck.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import com.joebuildsthings.gamedeck.OverlayService
import com.joebuildsthings.gamedeck.core.detect.UsageAccess
import com.joebuildsthings.gamedeck.data.prefs.GameDeckPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The lobby's side of the overlay, which lives in its own process. Commands are plain service
 * starts, allowed because a GameDeck screen is visible. startForegroundService would put a deadline
 * on the overlay's first moments, and a slow phone that misses it kills the app.
 */
object OverlayClient {
    private const val TAG = "GameDeckOverlay"

    private val _running = MutableStateFlow(false)
    /** True while the overlay process is watching for games. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var connected = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            _running.value = intent.getBooleanExtra(OverlayService.EXTRA_RUNNING, false)
        }
    }

    /** Starts listening for the overlay's state. Call from onStart. */
    fun connect(context: Context) {
        if (connected) return
        connected = true
        ContextCompat.registerReceiver(
            context.applicationContext, receiver, IntentFilter(OverlayService.ACTION_STATE), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    /** Call from onStop. */
    fun disconnect(context: Context) {
        if (!connected) return
        connected = false
        context.applicationContext.unregisterReceiver(receiver)
    }

    /** Starts watching for games, or asks a running overlay to report back. */
    fun watch(context: Context) = send(context, OverlayService.ACTION_START_AUTO, null)

    /** The lobby is about to open [packageName]: show the tab as soon as it is in front. */
    fun play(context: Context, packageName: String) {
        val auto = GameDeckPrefs.isAutoDetect(context) && UsageAccess.isGranted(context)
        send(context, if (auto) OverlayService.ACTION_START_AUTO else OverlayService.ACTION_SHOW, packageName)
    }

    /** Stops watching, removes every window and puts back every setting. */
    fun stop(context: Context) = send(context, OverlayService.ACTION_STOP, null)

    private fun send(context: Context, action: String, packageName: String?) {
        val intent = Intent(context, OverlayService::class.java).setAction(action)
        if (packageName != null) intent.putExtra(OverlayService.EXTRA_PACKAGE, packageName)
        try {
            context.startService(intent)
        } catch (e: IllegalStateException) {
            // The screen was already going away. The next resume tries again.
            Log.w(TAG, "The overlay was not started", e)
        }
    }
}
