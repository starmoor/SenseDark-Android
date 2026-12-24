package com.starmoor.sensedark.ui

import android.app.Application
import android.app.UiModeManager
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.PrefsRepository
import com.starmoor.sensedark.data.PrivilegeBackend
import com.starmoor.sensedark.data.RuntimeState
import com.starmoor.sensedark.data.SenseDarkPrefs
import com.starmoor.sensedark.data.SenseDarkSnapshot
import com.starmoor.sensedark.root.PrivilegedSystemController
import com.starmoor.sensedark.root.RootSystemController
import com.starmoor.sensedark.service.LightSensorMonitor
import com.starmoor.sensedark.service.SenseDarkService
import com.starmoor.sensedark.shizuku.ShizukuController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = PrefsRepository(appContext)

    val prefs: StateFlow<SenseDarkPrefs> = prefsRepo.prefsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SenseDarkPrefs())

    val snapshot: StateFlow<SenseDarkSnapshot> = RuntimeState.snapshot

    private val _showScheduleConflictDialog = MutableStateFlow(false)
    val showScheduleConflictDialog: StateFlow<Boolean> = _showScheduleConflictDialog.asStateFlow()

    init {
        ShizukuController.init()
        viewModelScope.launch {
            LightSensorMonitor(appContext).checkAvailability()
            refreshSystemState()
            val saved = prefsRepo.prefsFlow.first()
            PrivilegedSystemController.refreshAndResolveBackend(saved.privilegeBackend)
            if (saved.enabled && !RuntimeState.snapshot.value.serviceRunning) {
                SenseDarkService.start(appContext, foreground = saved.foregroundService)
            }
        }
    }

    fun refreshSystemState() {
        val uiModeManager = appContext.getSystemService(UiModeManager::class.java)
        val powerManager = appContext.getSystemService(PowerManager::class.java)
        val isDark = SenseDarkService.isSystemDark(appContext)
        val scheduleActive = SenseDarkService.isSystemScheduleActive(uiModeManager)
        val powerSaveActive = powerManager?.isPowerSaveMode == true
        val bgOpt = RootSystemController.isInDozeWhitelist(appContext)
        ShizukuController.refreshStatus()
        RuntimeState.update {
            it.copy(
                isDarkNow = isDark,
                systemScheduleActive = scheduleActive,
                powerSaveActive = powerSaveActive,
                backgroundOptimized = bgOpt
            )
        }
        viewModelScope.launch {
            PrivilegedSystemController.refreshAndResolveBackend(prefs.value.privilegeBackend)
        }
    }

    fun onMasterToggleRequested(enable: Boolean) {
        if (enable) {
            refreshSystemState()
            if (RuntimeState.snapshot.value.systemScheduleActive) {
                _showScheduleConflictDialog.value = true
                return
            }
        }
        applyEnabled(enable)
    }

    fun confirmTakeoverAndEnable() {
        _showScheduleConflictDialog.value = false
        applyEnabled(true)
    }

    fun dismissConflictDialog() {
        _showScheduleConflictDialog.value = false
    }

    private fun applyEnabled(enable: Boolean) {
        viewModelScope.launch {
            prefsRepo.setEnabled(enable)
            if (enable) {
                SenseDarkService.start(appContext, foreground = prefs.value.foregroundService)
            } else {
                SenseDarkService.stop(appContext)
            }
        }
    }

    fun retakeControl() {
        SenseDarkService.retakeControl(appContext, foreground = prefs.value.foregroundService)
    }

    fun resumeManual() {
        SenseDarkService.resumeManual(appContext, foreground = prefs.value.foregroundService)
    }

    fun updateForegroundService(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(foregroundService = enabled) }
        }
    }

    fun requestRoot() {
        viewModelScope.launch {
            val granted = RootSystemController.checkAndRequestRoot()
            PrivilegedSystemController.refreshAndResolveBackend(prefs.value.privilegeBackend)
            val bgOpt = RootSystemController.isInDozeWhitelist(appContext)
            RuntimeState.update { it.copy(backgroundOptimized = bgOpt) }
            RuntimeState.appendLog(
                System.currentTimeMillis(),
                if (granted) "Root access granted" else "Root access denied"
            )
        }
    }

    fun requestShizuku() {
        ShizukuController.requestPermission()
        viewModelScope.launch {
            PrivilegedSystemController.refreshAndResolveBackend(prefs.value.privilegeBackend)
        }
    }

    fun updatePrivilegeBackend(backend: PrivilegeBackend) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(privilegeBackend = backend) }
            PrivilegedSystemController.refreshAndResolveBackend(backend)
        }
    }

    fun optimizeBackground() {
        viewModelScope.launch {
            val ok = PrivilegedSystemController.optimizeBackgroundPolicy(appContext, prefs.value.privilegeBackend)
            RuntimeState.appendLog(
                System.currentTimeMillis(),
                if (ok) "Background policy optimized" else "Background policy optimization failed"
            )
        }
    }

    fun updateUpLux(value: Int) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { current ->
                val clampedUp = value.coerceIn(SenseDarkPrefs.MIN_UP_LUX, SenseDarkPrefs.MAX_UP_LUX)
                val adjustedDown = if (current.downLux >= clampedUp) {
                    (clampedUp - SenseDarkPrefs.MIN_LUX_GAP).coerceAtLeast(SenseDarkPrefs.MIN_DOWN_LUX)
                } else {
                    current.downLux
                }
                current.copy(upLux = clampedUp, downLux = adjustedDown)
            }
        }
    }

    fun updateDownLux(value: Int) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { current ->
                val maxDown = minOf(
                    SenseDarkPrefs.MAX_DOWN_LUX,
                    (current.upLux - SenseDarkPrefs.MIN_LUX_GAP).coerceAtLeast(SenseDarkPrefs.MIN_DOWN_LUX)
                )
                current.copy(downLux = value.coerceIn(SenseDarkPrefs.MIN_DOWN_LUX, maxDown))
            }
        }
    }

    fun updateSwitchDelay(value: Int) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(switchDelaySec = value.coerceIn(0, 15)) }
        }
    }

    fun updateSamplingInterval(value: Int) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(samplingIntervalSec = value.coerceIn(1, 15)) }
        }
    }

    fun updatePauseOnManual(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(pauseOnManual = enabled) }
        }
    }

    fun updateStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(startOnBoot = enabled) }
        }
    }

    fun updatePowerSavePolicy(policy: PowerSavePolicy) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(powerSavePolicy = policy) }
        }
    }

    fun updatePowerSaveSamplingInterval(value: Int) {
        viewModelScope.launch {
            prefsRepo.updatePrefs { it.copy(powerSaveSamplingIntervalSec = value.coerceIn(10, 60)) }
        }
    }

    fun resetToDefaults() {
        viewModelScope.launch {
            val d = SenseDarkPrefs()
            prefsRepo.updatePrefs {
                it.copy(
                    upLux = d.upLux,
                    downLux = d.downLux,
                    switchDelaySec = d.switchDelaySec,
                    samplingIntervalSec = d.samplingIntervalSec,
                    pauseOnManual = d.pauseOnManual,
                    powerSavePolicy = d.powerSavePolicy,
                    powerSaveSamplingIntervalSec = d.powerSaveSamplingIntervalSec
                )
            }
        }
    }

    fun testSwitchDark(dark: Boolean) {
        viewModelScope.launch {
            SenseDarkService.notifyTestSelfSwitch(appContext, dark)
            val result = PrivilegedSystemController.setDarkMode(appContext, dark, prefs.value.privilegeBackend)
            val label = if (dark) "dark" else "light"
            if (result.isSuccess) {
                RuntimeState.update { it.copy(lastError = null) }
                RuntimeState.appendLog(System.currentTimeMillis(), "Manual test -> $label")
            } else {
                val err = result.exceptionOrNull()?.message ?: "unknown error"
                RuntimeState.update { it.copy(lastError = err) }
                RuntimeState.appendLog(System.currentTimeMillis(), "Manual test $label failed: $err")
            }
        }
    }

    fun stopAndExit(onFinished: () -> Unit) {
        viewModelScope.launch {
            prefsRepo.setEnabled(false)
            SenseDarkService.stop(appContext)
            onFinished()
        }
    }
}
