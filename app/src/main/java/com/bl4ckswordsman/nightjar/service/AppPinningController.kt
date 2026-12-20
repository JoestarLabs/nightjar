package com.bl4ckswordsman.nightjar.service

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.bl4ckswordsman.nightjar.BuildConfig
import com.bl4ckswordsman.nightjar.shizuku.IShizukuUnpinService
import com.bl4ckswordsman.nightjar.shizuku.ShizukuUnpinUserService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Current availability and authorization state of optional Shizuku integration.
 */
enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    AUTHORIZED,
}

/**
 * Encapsulates Android screen-pinning state queries, keyguard/screen queries, and optional
 * Shizuku-backed unpinning behind a testable Hilt-injectable boundary.
 */
interface AppPinningController {
    /** Returns true when the device is in lock task / screen pinning mode. */
    fun isAppPinned(): Boolean

    /** Returns true when the system keyguard (lock screen) is currently locked. */
    fun isKeyguardLocked(): Boolean

    /** Returns true when the screen is interactive (on). */
    fun isScreenInteractive(): Boolean

    /** Returns the current [ShizukuStatus] without throwing if Shizuku is absent or stopped. */
    fun getShizukuStatus(): ShizukuStatus

    /** Requests Shizuku permission if Shizuku is running and supported. */
    fun requestShizukuPermission(requestCode: Int)

    /**
     * Attempts to exit screen pinning via a transient Shizuku UserService.
     * Returns true only when [isAppPinned] subsequently reports false.
     */
    suspend fun tryUnpinViaShizuku(): Boolean

    /**
     * Registers sticky binder-received, binder-dead, and permission-result listeners.
     * Returns an idempotent unregister lambda.
     */
    fun registerShizukuListeners(
        onBinderChanged: () -> Unit,
        onPermissionResult: (requestCode: Int, grantResult: Int) -> Unit,
    ): () -> Unit
}

/**
 * Production [AppPinningController] using system services and optional Shizuku API 13+.
 */
@Singleton
class AndroidAppPinningController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AppPinningController {

    override fun isAppPinned(): Boolean {
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        return am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }

    override fun isKeyguardLocked(): Boolean {
        return context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    }

    override fun isScreenInteractive(): Boolean {
        return context.getSystemService(PowerManager::class.java)?.isInteractive != false
    }

    override fun getShizukuStatus(): ShizukuStatus {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (binderAlive) {
            val supported = runCatching { !Shizuku.isPreV11() }.getOrDefault(false)
            if (!supported) return ShizukuStatus.NOT_RUNNING
            val granted = runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            return if (granted) ShizukuStatus.AUTHORIZED else ShizukuStatus.PERMISSION_REQUIRED
        }

        val installed = runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE_NAME, 0)
            true
        }.getOrDefault(false)
        return if (installed) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
    }

    override fun requestShizukuPermission(requestCode: Int) {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(requestCode)
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to request Shizuku permission", e)
        }
    }

    override fun registerShizukuListeners(
        onBinderChanged: () -> Unit,
        onPermissionResult: (requestCode: Int, grantResult: Int) -> Unit,
    ): () -> Unit {
        val receivedListener = Shizuku.OnBinderReceivedListener { onBinderChanged() }
        val deadListener = Shizuku.OnBinderDeadListener { onBinderChanged() }
        val permListener = Shizuku.OnRequestPermissionResultListener { code, result ->
            onPermissionResult(code, result)
        }

        runCatching { Shizuku.addBinderReceivedListenerSticky(receivedListener) }
        runCatching { Shizuku.addBinderDeadListener(deadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permListener) }

        val unregistered = AtomicBoolean(false)
        return {
            if (unregistered.compareAndSet(false, true)) {
                runCatching { Shizuku.removeBinderReceivedListener(receivedListener) }
                runCatching { Shizuku.removeBinderDeadListener(deadListener) }
                runCatching { Shizuku.removeRequestPermissionResultListener(permListener) }
            }
        }
    }

    override suspend fun tryUnpinViaShizuku(): Boolean {
        val status = getShizukuStatus()
        if (status != ShizukuStatus.AUTHORIZED) {
            Log.d(TAG, "Skipping Shizuku unpin: status=$status")
            return false
        }

        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuUnpinUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("unpin")
            .debuggable(false)
            .version(BuildConfig.VERSION_CODE)
            .tag(USER_SERVICE_TAG)

        val unpinCommandSucceeded = try {
            invokeUnpinUserService(args)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unpin via Shizuku UserService", e)
            false
        }

        if (!unpinCommandSucceeded) {
            Log.w(TAG, "Shizuku unpin UserService did not report success")
            return false
        }

        // Wait briefly for AOSP LockTaskController.performStopLockTask() to finish and
        // re-enable the keyguard before returning success.
        var elapsedMs = 0L
        while (elapsedMs <= UNPIN_CONFIRM_TIMEOUT_MS) {
            if (!isAppPinned()) return true
            delay(UNPIN_POLL_INTERVAL_MS)
            elapsedMs += UNPIN_POLL_INTERVAL_MS
        }
        val unpinned = !isAppPinned()
        if (!unpinned) {
            Log.w(TAG, "Shizuku unpin command succeeded but device remained pinned after ${UNPIN_CONFIRM_TIMEOUT_MS}ms")
        }
        return unpinned
    }

    private suspend fun invokeUnpinUserService(args: Shizuku.UserServiceArgs): Boolean {
        val connectionHolder = arrayOfNulls<ServiceConnection>(1)
        return try {
            val remoteBinder = withTimeoutOrNull(BIND_TIMEOUT_MS) {
                suspendCancellableCoroutine<IBinder?> { cont ->
                    val resumed = AtomicBoolean(false)
                    val connection = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                            if (resumed.compareAndSet(false, true)) {
                                cont.resume(service)
                            }
                        }

                        override fun onServiceDisconnected(name: ComponentName?) {
                            if (resumed.compareAndSet(false, true)) {
                                cont.resume(null)
                            }
                        }
                    }
                    connectionHolder[0] = connection

                    cont.invokeOnCancellation {
                        runCatching { Shizuku.unbindUserService(args, connection, true) }
                    }

                    try {
                        Shizuku.bindUserService(args, connection)
                    } catch (e: Exception) {
                        Log.w(TAG, "Shizuku.bindUserService threw", e)
                        if (resumed.compareAndSet(false, true)) {
                            cont.resume(null)
                        }
                    }
                }
            }
            if (remoteBinder == null) {
                Log.w(TAG, "Timed out binding Shizuku UserService after ${BIND_TIMEOUT_MS}ms")
                return false
            }

            withContext(Dispatchers.IO) {
                try {
                    IShizukuUnpinService.Stub.asInterface(remoteBinder).stopLockTaskMode()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Remote stopLockTaskMode call failed", e)
                    false
                }
            }
        } finally {
            connectionHolder[0]?.let { conn ->
                runCatching { Shizuku.unbindUserService(args, conn, true) }
            }
        }
    }

    companion object {
        private const val TAG = "AppPinningController"
        const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
        private const val USER_SERVICE_TAG = "nightjar_unpin"
        private const val BIND_TIMEOUT_MS = 6_000L
        private const val UNPIN_CONFIRM_TIMEOUT_MS = 1_000L
        private const val UNPIN_POLL_INTERVAL_MS = 50L
    }
}
