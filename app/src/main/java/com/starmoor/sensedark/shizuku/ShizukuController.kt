package com.starmoor.sensedark.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.starmoor.sensedark.BuildConfig
import com.starmoor.sensedark.ISenseDarkShellService
import com.starmoor.sensedark.data.RuntimeState
import com.starmoor.sensedark.data.ShizukuStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

object ShizukuController {

    private const val REQUEST_CODE_PERMISSION = 1001
    private const val BIND_TIMEOUT_MS = 5000L

    private val mutex = Mutex()
    @Volatile
    private var initialized = false
    @Volatile
    private var shellService: ISenseDarkShellService? = null
    @Volatile
    private var pendingConnect: CompletableDeferred<ISenseDarkShellService?>? = null
    private var boundArgs: Shizuku.UserServiceArgs? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_PERMISSION) {
                val status = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    ShizukuStatus.GRANTED
                } else {
                    ShizukuStatus.DENIED
                }
                RuntimeState.update { it.copy(shizukuStatus = status) }
            }
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val proxy = service?.let { ISenseDarkShellService.Stub.asInterface(it) }
            shellService = proxy
            pendingConnect?.complete(proxy)
            pendingConnect = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            pendingConnect?.complete(null)
            pendingConnect = null
        }
    }

    @Synchronized
    fun init() {
        if (initialized) return
        initialized = true
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshStatus()
    }

    fun refreshStatus(): ShizukuStatus {
        init()
        val status = when {
            !Shizuku.pingBinder() -> ShizukuStatus.NOT_RUNNING
            Shizuku.isPreV11() -> ShizukuStatus.DENIED
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuStatus.GRANTED
            Shizuku.shouldShowRequestPermissionRationale() -> ShizukuStatus.DENIED
            else -> ShizukuStatus.PERMISSION_REQUIRED
        }
        RuntimeState.update { it.copy(shizukuStatus = status) }
        return status
    }

    fun requestPermission() {
        val status = refreshStatus()
        if (status == ShizukuStatus.PERMISSION_REQUIRED || status == ShizukuStatus.DENIED) {
            runCatching { Shizuku.requestPermission(REQUEST_CODE_PERMISSION) }
        }
    }

    suspend fun exec(context: Context, command: Array<String>): Result<Unit> = withContext(Dispatchers.IO) {
        val status = refreshStatus()
        if (status != ShizukuStatus.GRANTED) {
            return@withContext Result.failure(IllegalStateException("Shizuku unavailable ($status)"))
        }

        val code = execWithRetry(context, command)
        if (code == 0) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Shizuku command exited with $code"))
        }
    }

    private suspend fun execWithRetry(context: Context, command: Array<String>): Int {
        repeat(2) { attempt ->
            val service = getOrBindService(context) ?: return -1
            try {
                return service.execCommand(command)
            } catch (_: Throwable) {
                shellService = null
                if (attempt == 1) return -1
            }
        }
        return -1
    }

    fun unbind() {
        val args = boundArgs ?: return
        runCatching {
            Shizuku.unbindUserService(args, serviceConnection, true)
        }
        shellService = null
        boundArgs = null
    }

    private suspend fun getOrBindService(context: Context): ISenseDarkShellService? = mutex.withLock {
        val existing = shellService
        if (existing != null && existing.asBinder().pingBinder()) {
            return existing
        }

        val deferred = CompletableDeferred<ISenseDarkShellService?>()
        pendingConnect = deferred
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
        boundArgs = args

        val bindRequested = runCatching {
            Shizuku.bindUserService(args, serviceConnection)
            true
        }.getOrElse {
            pendingConnect = null
            false
        }
        if (!bindRequested) return null

        return try {
            withTimeoutOrNull(BIND_TIMEOUT_MS) {
                deferred.await()
            }
        } finally {
            if (pendingConnect === deferred) {
                pendingConnect = null
            }
        }
    }
}
