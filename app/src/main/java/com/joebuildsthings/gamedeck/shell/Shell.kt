package com.joebuildsthings.gamedeck.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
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

/** A successful setting read. [value] is null when the key is unset on the device. */
data class SettingValue(val value: String?)

/**
 * Client side of the Shizuku bridge. Shizuku gives an app the same privileges as `adb shell`
 * without root, which real FPS readings and Boost need. The privileged process is started
 * only while a caller needs it and torn down with [unbind], so it holds no memory while idle.
 * Every method returns null or false when Shizuku is missing or the call fails.
 */
object Shell {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val TAG = "GameDeckShell"
    private const val REQUEST_CODE = 4210
    private const val BIND_WAIT_STEPS = 30
    private const val BIND_WAIT_MS = 100L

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

    /** Null when the read failed, which callers must not confuse with an unset key. */
    suspend fun getSystemSetting(key: String): SettingValue? =
        call("getSystemSetting") { SettingValue(it.getSystemSetting(key)) }

    suspend fun putSystemSetting(key: String, value: String): Boolean =
        call("putSystemSetting") { it.putSystemSetting(key, value) } == true

    suspend fun deleteSystemSetting(key: String): Boolean =
        call("deleteSystemSetting") { it.deleteSystemSetting(key) } == true

    suspend fun setGameMode(mode: String, packageName: String): Boolean =
        call("setGameMode") { it.setGameMode(mode, packageName) } == true

    suspend fun killCachedApps(): Boolean = call("killCachedApps") { it.killCachedApps() } == true

    suspend fun listSurfaceFlingerLayers(): String? = call("listSurfaceFlingerLayers") { it.listSurfaceFlingerLayers() }

    suspend fun getSurfaceFlingerLatency(layer: String): String? =
        call("getSurfaceFlingerLatency") { it.getSurfaceFlingerLatency(layer) }

    /** Stops the privileged process once no call is in flight. The next call starts it again. */
    suspend fun unbind() = mutex.withLock {
        withContext(Dispatchers.Main) {
            if (service == null && !binding) return@withContext
            service = null
            binding = false
            if (_state.value == ShellState.Ready) {
                try {
                    Shizuku.unbindUserService(args, connection, true)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Unbinding the shell service failed", e)
                }
            }
        }
    }

    private suspend fun <T> call(name: String, block: (IShellService) -> T): T? {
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
