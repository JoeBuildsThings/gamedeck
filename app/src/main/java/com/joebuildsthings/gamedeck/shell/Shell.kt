package com.joebuildsthings.gamedeck.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.joebuildsthings.gamedeck.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ShellState { NotInstalled, NotRunning, NeedsPermission, Ready }

/**
 * Bridge to Shizuku. Shizuku gives an app the same privileges as `adb shell` without root,
 * which is what real FPS readings and the Boost tools need. Everything degrades gracefully
 * when it is missing: callers get null and the UI shows how to set it up.
 */
object Shell {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4210

    private val _state = MutableStateFlow(ShellState.NotInstalled)
    val state: StateFlow<ShellState> = _state.asStateFlow()

    @Volatile private var service: IShellService? = null
    @Volatile private var binding = false
    private var appContext: Context? = null
    private val mutex = Mutex()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) IShellService.Stub.asInterface(binder) else null
            binding = false
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            binding = false
        }
    }

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky { refreshState() }
        Shizuku.addBinderDeadListener {
            service = null
            binding = false
            refreshState()
        }
        Shizuku.addRequestPermissionResultListener { _, _ -> refreshState() }
        refreshState()
    }

    fun refreshState() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        _state.value = when {
            alive && runCatching { Shizuku.isPreV11() }.getOrDefault(true) -> ShellState.NotRunning
            alive && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShellState.Ready
            alive -> ShellState.NeedsPermission
            isInstalled() -> ShellState.NotRunning
            else -> ShellState.NotInstalled
        }
    }

    fun requestPermission() {
        runCatching { if (Shizuku.pingBinder() && !Shizuku.isPreV11()) Shizuku.requestPermission(REQUEST_CODE) }
    }

    private fun isInstalled(): Boolean {
        val pm = appContext?.packageManager ?: return false
        return runCatching { pm.getPackageInfo(SHIZUKU_PACKAGE, 0); true }.getOrDefault(false)
    }

    private fun bindIfNeeded() {
        if (service != null || binding || _state.value != ShellState.Ready) return
        binding = true
        runCatching { Shizuku.bindUserService(args, connection) }.onFailure { binding = false }
    }

    /** Runs [command] with shell privileges. Null when Shizuku is unavailable or the call fails. */
    suspend fun run(command: String): String? {
        if (_state.value != ShellState.Ready) return null
        withContext(Dispatchers.Main) { bindIfNeeded() }
        var svc = service
        var waited = 0
        while (svc == null && waited < 30) {
            delay(100)
            waited++
            svc = service
        }
        val ready = svc ?: return null
        return withContext(Dispatchers.IO) {
            mutex.withLock { runCatching { ready.exec(command) }.getOrNull() }
        }
    }
}
