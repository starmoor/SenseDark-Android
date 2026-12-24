package com.starmoor.sensedark.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.starmoor.sensedark.data.PrefsRepository
import com.starmoor.sensedark.data.RuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PrefsRepository(appContext).prefsFlow.first()
                if (prefs.enabled && prefs.startOnBoot) {
                    SenseDarkService.startFromBoot(appContext, foreground = prefs.foregroundService)
                }
            } catch (e: Exception) {
                RuntimeState.appendLog(
                    System.currentTimeMillis(),
                    "Boot auto-start failed: ${e.message ?: e.javaClass.simpleName}"
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
