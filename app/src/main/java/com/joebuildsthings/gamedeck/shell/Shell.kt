package com.joebuildsthings.gamedeck.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.os.RemoteException
import android.util.Log
import com.joebuildsthings.gamedeck.BuildConfig
import com.joebuildsthings.gamedeck.core.tune.GameTune
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShellState { NotInstalled, NotRunning, NeedsPermission, Ready }

/**
 * Client side of the Shizuku bridge. Shizuku gives an app the same privileges as `adb shell`
 * without root. GameDeck needs it for a few seconds at a time: once to allow frame times, when the
 * player changes a game's resolution or frame rate, and for Boost. The privileged process ends by
 * itself shortly after the last call. Lobby process only; the overlay asks through [ShellReceiver].
 * Every method returns null or false when Shizuku is missing or the call fails.
 */
object Shell {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val TAG = "GameDeckShell"
    private const val REQUEST_CODE = 4210
    /** Starting the privileged process means starting a whole runtime; a cheap phone needs seconds. */
    private const val BIND_WAIT_STEPS = 200
    private const val BIND_WAIT_MS = 100L
    private const val LINGER_MS = 5_000L
    /** Raise it with every change to IShellService, or Shizuku may hand back an old process. */
    private const val SERVICE_VERSION = 101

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
            .version(SERVICE_VERSION)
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
        _state.value = try {
            val alive = Shizuku.pingBinder()
            when {
                alive && Shizuku.isPreV11() -> ShellState.NotRunning
                alive && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShellState.Ready
                alive -> ShellState.NeedsPermission
                isInstalled() -> ShellState.NotRunning
                else -> ShellState.NotInstalled
            }
        } catch (e: RuntimeException) {
            // The binder can die between the ping and the permission check.
            Log.w(TAG, "Shizuku state check failed", e)
            if (isInstalled()) ShellState.NotRunning else ShellState.NotInstalled
        }
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) Shizuku.requestPermission(REQUEST_CODE)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Shizuku permission request failed", e)
        }
    }

    private fun isInstalled(): Boolean {
        val pm = appContext?.packageManager ?: return false
        return try {
            pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** True when the player started Shizuku with root. */
    val isRoot: Boolean
        get() = try {
            _state.value == ShellState.Ready && Shizuku.getUid() == 0
        } catch (e: RuntimeException) {
            Log.w(TAG, "Shizuku uid check failed", e)
            false
        }

    /** Waits for Shizuku to hand over its binder, which takes a moment in a process that just started. */
    suspend fun awaitReady(timeoutMs: Long): Boolean {
        refreshState()
        return _state.value == ShellState.Ready || withTimeoutOrNull(timeoutMs) { _state.first { it == ShellState.Ready } } != null
    }

    suspend fun grantAccess(): Boolean = call("grantAccess") { it.grantAccess() } == true

    suspend fun closeSpareApps(): Boolean = call("closeSpareApps") { it.closeSpareApps() } == true

    /** What the core groups used before, or null when nothing was changed. */
    suspend fun holdCpuAtTop(): String? = call("holdCpuAtTop") { it.holdCpuAtTop() }?.ifEmpty { null }

    suspend fun restoreCpu(before: String): Boolean = call("restoreCpu") { it.restoreCpu(before) } == true

    /** What Android reports for the game afterwards, or null when the call failed. */
    suspend fun setGameTune(packageName: String, tune: GameTune): String? =
        call("setGameTune") { it.setGameTune(packageName, tune.resolution, tune.frameCap) }

    suspend fun resetGameMode(packageName: String): Boolean =
        call("resetGameMode") { it.resetGameMode(packageName) } == true

    suspend fun putSystemSetting(key: String, value: String): Boolean =
        call("putSystemSetting") { it.putSystemSetting(key, value) } == true

    suspend fun deleteSystemSetting(key: String): Boolean =
        call("deleteSystemSetting") { it.deleteSystemSetting(key) } == true

    private val main = Handler(Looper.getMainLooper())
    private val release = Runnable { if (mutex.tryLock()) try { unbind() } finally { mutex.unlock() } }

    /** Stops the privileged process. The next call starts it again. */
    private fun unbind() {
        if (service == null && !binding) return
        service = null
        binding = false
        if (_state.value != ShellState.Ready) return
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unbinding the shell service failed", e)
        }
    }

    private suspend fun <T> call(name: String, block: (IShellService) -> T): T? {
        main.removeCallbacks(release)
        try {
            return run(name, block)
        } finally {
            main.removeCallbacks(release)
            main.postDelayed(release, LINGER_MS)
        }
    }

    private suspend fun <T> run(name: String, block: (IShellService) -> T): T? {
        if (_state.value != ShellState.Ready) return null
        val svc = awaitService() ?: return null
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!svc.asBinder().isBinderAlive) {
                    service = null
                    return@withLock null
                }
                try {
                    block(svc)
                } catch (e: DeadObjectException) {
                    service = null
                    Log.w(TAG, "$name: shell process died", e)
                    null
                } catch (e: RemoteException) {
                    service = null
                    Log.w(TAG, "$name: Binder call failed", e)
                    null
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "$name: rejected by policy", e)
                    null
                } catch (e: SecurityException) {
                    Log.w(TAG, "$name: caller refused", e)
                    null
                }
            }
        }
    }

    private suspend fun awaitService(): IShellService? {
        withContext(Dispatchers.Main) { bindIfNeeded() }
        repeat(BIND_WAIT_STEPS) {
            service?.let { return it }
            delay(BIND_WAIT_MS)
        }
        binding = false
        return service.also { if (it == null) Log.w(TAG, "Shell service did not connect in time") }
    }

    private fun bindIfNeeded() {
        if (service != null || binding || _state.value != ShellState.Ready) return
        binding = true
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: RuntimeException) {
            binding = false
            Log.w(TAG, "Binding the shell service failed", e)
        }
    }
}
