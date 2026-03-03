package com.starmoor.sensedark.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RootStatus { UNKNOWN, GRANTED, DENIED }

enum class ShizukuStatus { UNKNOWN, NOT_RUNNING, PERMISSION_REQUIRED, GRANTED, DENIED }

enum class ActiveBackend { NONE, SHIZUKU, ROOT }

data class DiagnosticEvent(
    val timestampMs: Long,
    val message: String
)

data class SenseDarkSnapshot(
    val serviceRunning: Boolean = false,
    val sensorActive: Boolean = false,
    val sensorAvailable: Boolean = true,
    val liveLux: Float? = null,
    val isDarkNow: Boolean = false,
    val pausedByManual: Boolean = false,
    val pausedByPowerSave: Boolean = false,
    val powerSaveActive: Boolean = false,
    val yieldedToSystemSchedule: Boolean = false,
    val systemScheduleActive: Boolean = false,
    val screenOff: Boolean = false,
    val pendingTargetDark: Boolean? = null,
    val rootStatus: RootStatus = RootStatus.UNKNOWN,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.UNKNOWN,
    val activeBackend: ActiveBackend = ActiveBackend.NONE,
    val backgroundOptimized: Boolean = false,
    val lastError: String? = null,
    val recentLogs: List<DiagnosticEvent> = emptyList()
)

object RuntimeState {
    private const val MAX_LOGS = 20

    private val _snapshot = MutableStateFlow(SenseDarkSnapshot())
    val snapshot: StateFlow<SenseDarkSnapshot> = _snapshot.asStateFlow()

    fun update(transform: (SenseDarkSnapshot) -> SenseDarkSnapshot) {
        _snapshot.update(transform)
    }

    fun appendLog(timestampMs: Long, message: String) {
        _snapshot.update { current ->
            val updatedLogs = (listOf(DiagnosticEvent(timestampMs, message)) + current.recentLogs)
                .take(MAX_LOGS)
            current.copy(recentLogs = updatedLogs)
        }
    }
}
