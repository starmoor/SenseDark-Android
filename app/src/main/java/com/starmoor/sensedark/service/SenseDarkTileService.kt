package com.starmoor.sensedark.service

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.PrefsRepository
import com.starmoor.sensedark.data.RuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SenseDarkTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        tileScope.launch {
            updateTileState()
        }
    }

    override fun onClick() {
        super.onClick()
        tileScope.launch {
            val repo = PrefsRepository(applicationContext)
            val prefs = repo.prefsFlow.first()
            val snapshot = RuntimeState.snapshot.value

            if (prefs.enabled && snapshot.yieldedToSystemSchedule) {
                SenseDarkService.retakeControl(applicationContext, foreground = prefs.foregroundService)
            } else {
                val nextEnabled = !prefs.enabled
                repo.setEnabled(nextEnabled)
                if (nextEnabled) {
                    SenseDarkService.start(applicationContext, foreground = prefs.foregroundService)
                } else {
                    SenseDarkService.stop(applicationContext)
                }
            }
            updateTileState()
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    private suspend fun updateTileState() {
        val tile = qsTile ?: return
        val prefs = PrefsRepository(applicationContext).prefsFlow.first()
        val snapshot = RuntimeState.snapshot.value

        val (state, subtitleRes) = when {
            !prefs.enabled -> Tile.STATE_INACTIVE to R.string.tile_off
            snapshot.yieldedToSystemSchedule -> Tile.STATE_INACTIVE to R.string.tile_yielded
            snapshot.pausedByManual -> Tile.STATE_ACTIVE to R.string.tile_paused
            else -> Tile.STATE_ACTIVE to R.string.tile_running
        }

        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_sensedark_mono)
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(subtitleRes)
        }
        tile.state = state
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, SenseDarkTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}
