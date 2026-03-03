package com.starmoor.sensedark.root

import android.content.Context
import com.starmoor.sensedark.data.ActiveBackend
import com.starmoor.sensedark.data.PrivilegeBackend
import com.starmoor.sensedark.data.RootStatus
import com.starmoor.sensedark.data.RuntimeState
import com.starmoor.sensedark.data.ShizukuStatus
import com.starmoor.sensedark.shizuku.ShizukuController

object PrivilegedSystemController {

    suspend fun refreshAndResolveBackend(preferred: PrivilegeBackend): ActiveBackend {
        val shizukuStatus = ShizukuController.refreshStatus()
        val shizukuReady = shizukuStatus == ShizukuStatus.GRANTED

        val active = when (preferred) {
            PrivilegeBackend.SHIZUKU -> if (shizukuReady) ActiveBackend.SHIZUKU else ActiveBackend.NONE
            PrivilegeBackend.ROOT -> {
                val rootReady = RootSystemController.checkAndRequestRoot()
                if (rootReady) ActiveBackend.ROOT else ActiveBackend.NONE
            }
            PrivilegeBackend.AUTO -> {
                if (shizukuReady) {
                    ActiveBackend.SHIZUKU
                } else if (RootSystemController.checkAndRequestRoot()) {
                    ActiveBackend.ROOT
                } else {
                    ActiveBackend.NONE
                }
            }
        }
        RuntimeState.update { it.copy(activeBackend = active) }
        return active
    }

    suspend fun setDarkMode(
        context: Context,
        dark: Boolean,
        preferred: PrivilegeBackend
    ): Result<Unit> {
        val backend = resolveForExecution(preferred)
        RuntimeState.update { it.copy(activeBackend = backend) }

        return when (backend) {
            ActiveBackend.SHIZUKU -> setDarkModeViaShizuku(context, dark)
            ActiveBackend.ROOT -> RootSystemController.setDarkMode(dark)
            ActiveBackend.NONE -> Result.failure(IllegalStateException("No Shizuku or Root permission available"))
        }
    }

    suspend fun optimizeBackgroundPolicy(
        context: Context,
        preferred: PrivilegeBackend
    ): Boolean {
        val backend = resolveForExecution(preferred)
        RuntimeState.update { it.copy(activeBackend = backend) }

        return when (backend) {
            ActiveBackend.SHIZUKU -> optimizeViaShizuku(context)
            ActiveBackend.ROOT -> RootSystemController.optimizeBackgroundPolicy(context)
            ActiveBackend.NONE -> false
        }
    }

    private suspend fun resolveForExecution(preferred: PrivilegeBackend): ActiveBackend {
        val shizukuReady = ShizukuController.refreshStatus() == ShizukuStatus.GRANTED
        return when (preferred) {
            PrivilegeBackend.SHIZUKU -> if (shizukuReady) ActiveBackend.SHIZUKU else ActiveBackend.NONE
            PrivilegeBackend.ROOT -> {
                if (RuntimeState.snapshot.value.rootStatus == RootStatus.GRANTED ||
                    RootSystemController.checkAndRequestRoot()
                ) {
                    ActiveBackend.ROOT
                } else {
                    ActiveBackend.NONE
                }
            }
            PrivilegeBackend.AUTO -> {
                if (shizukuReady) {
                    ActiveBackend.SHIZUKU
                } else if (RuntimeState.snapshot.value.rootStatus == RootStatus.GRANTED ||
                    RootSystemController.checkAndRequestRoot()
                ) {
                    ActiveBackend.ROOT
                } else {
                    ActiveBackend.NONE
                }
            }
        }
    }

    private suspend fun setDarkModeViaShizuku(context: Context, dark: Boolean): Result<Unit> {
        val nightArg = if (dark) "yes" else "no"
        val primary = ShizukuController.exec(context, arrayOf("cmd", "uimode", "night", nightArg))
        if (primary.isSuccess) return primary

        val secureValue = if (dark) "2" else "1"
        return ShizukuController.exec(context, arrayOf("settings", "put", "secure", "ui_night_mode", secureValue))
    }

    private suspend fun optimizeViaShizuku(context: Context): Boolean {
        val pkg = context.packageName
        val r1 = ShizukuController.exec(context, arrayOf("dumpsys", "deviceidle", "whitelist", "+$pkg"))
        ShizukuController.exec(context, arrayOf("appops", "set", pkg, "RUN_IN_BACKGROUND", "allow"))
        ShizukuController.exec(context, arrayOf("appops", "set", pkg, "RUN_ANY_IN_BACKGROUND", "allow"))
        val optimized = r1.isSuccess || RootSystemController.isInDozeWhitelist(context)
        RuntimeState.update { it.copy(backgroundOptimized = optimized) }
        return optimized
    }
}
