package com.starmoor.sensedark.root

import android.content.Context
import android.os.PowerManager
import com.starmoor.sensedark.data.RootStatus
import com.starmoor.sensedark.data.RuntimeState
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object RootSystemController {

    suspend fun checkAndRequestRoot(): Boolean = withContext(Dispatchers.IO) {
        val shell = Shell.getShell()
        val granted = shell.isRoot
        RuntimeState.update {
            it.copy(rootStatus = if (granted) RootStatus.GRANTED else RootStatus.DENIED)
        }
        granted
    }

    suspend fun setDarkMode(dark: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val shell = Shell.getShell()
        if (!shell.isRoot) {
            RuntimeState.update { it.copy(rootStatus = RootStatus.DENIED) }
            return@withContext Result.failure(IllegalStateException("Root access denied"))
        }
        RuntimeState.update { it.copy(rootStatus = RootStatus.GRANTED) }

        val nightArg = if (dark) "yes" else "no"
        val primary = Shell.cmd("cmd uimode night $nightArg").exec()
        if (primary.isSuccess) {
            return@withContext Result.success(Unit)
        }

        val secureValue = if (dark) 2 else 1
        val fallback = Shell.cmd("settings put secure ui_night_mode $secureValue").exec()
        if (fallback.isSuccess) {
            return@withContext Result.success(Unit)
        }

        val err = (primary.err + fallback.err).joinToString("; ").ifBlank {
            "cmd uimode exited with ${primary.code}, fallback exited with ${fallback.code}"
        }
        Result.failure(IllegalStateException(err))
    }

    suspend fun optimizeBackgroundPolicy(context: Context): Boolean = withContext(Dispatchers.IO) {
        val shell = Shell.getShell()
        if (!shell.isRoot) {
            RuntimeState.update { it.copy(rootStatus = RootStatus.DENIED) }
            return@withContext false
        }
        val pkg = context.packageName
        val result = Shell.cmd(
            "dumpsys deviceidle whitelist +$pkg",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow"
        ).exec()
        val optimized = result.isSuccess || isInDozeWhitelist(context)
        RuntimeState.update {
            it.copy(
                rootStatus = RootStatus.GRANTED,
                backgroundOptimized = optimized
            )
        }
        optimized
    }

    fun isInDozeWhitelist(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}
