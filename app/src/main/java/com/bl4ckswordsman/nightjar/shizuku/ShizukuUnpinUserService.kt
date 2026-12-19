package com.bl4ckswordsman.nightjar.shizuku

import android.content.Context
import android.util.Log
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shizuku UserService running with shell (uid=2000) or root privileges to exit Android
 * Screen Pinning (`LOCK_TASK_MODE_PINNED`) when the timer expires.
 */
class ShizukuUnpinUserService() : IShizukuUnpinService.Stub() {

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun stopLockTaskMode(): Boolean {
        if (runCommand(arrayOf("/system/bin/cmd", "activity", "task", "lock", "stop"))) {
            return true
        }
        return runCommand(arrayOf("/system/bin/am", "task", "lock", "stop"))
    }

    override fun destroy() {
        exitProcess(0)
    }

    private fun runCommand(command: Array<String>): Boolean {
        var process: Process? = null
        return try {
            process = ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                Log.w(TAG, "Command timed out: ${command.joinToString(" ")}")
                false
            } else {
                process.exitValue() == 0
            }
        } catch (e: Exception) {
            Log.w(TAG, "Command failed: ${command.joinToString(" ")}", e)
            false
        } finally {
            process?.destroy()
        }
    }

    private companion object {
        const val TAG = "ShizukuUnpinUserService"
        const val COMMAND_TIMEOUT_SECONDS = 2L
    }
}
