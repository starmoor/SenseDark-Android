package com.starmoor.sensedark.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.starmoor.sensedark.data.AppLanguage
import com.starmoor.sensedark.data.LocaleHelper
import com.starmoor.sensedark.ui.theme.SenseDarkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var currentLanguage by mutableStateOf(AppLanguage.SYSTEM)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentLanguage = LocaleHelper.getSavedLanguage(this)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.prefs.collectAsStateWithLifecycle()
            val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
            val showConflictDialog by viewModel.showScheduleConflictDialog.collectAsStateWithLifecycle()

            SenseDarkTheme {
                SenseDarkScreen(
                    prefs = prefs,
                    snapshot = snapshot,
                    currentLanguage = currentLanguage,
                    showScheduleConflictDialog = showConflictDialog,
                    onMasterToggle = { enable -> viewModel.onMasterToggleRequested(enable) },
                    onConfirmTakeover = { viewModel.confirmTakeoverAndEnable() },
                    onDismissConflictDialog = { viewModel.dismissConflictDialog() },
                    onRetakeControl = { viewModel.retakeControl() },
                    onResumeManual = { viewModel.resumeManual() },
                    onRequestRoot = { viewModel.requestRoot() },
                    onRequestShizuku = { viewModel.requestShizuku() },
                    onPrivilegeBackendChange = { viewModel.updatePrivilegeBackend(it) },
                    onForegroundServiceChange = { viewModel.updateForegroundService(it) },
                    onOptimizeBackground = { viewModel.optimizeBackground() },
                    onUpLuxChange = { viewModel.updateUpLux(it) },
                    onDownLuxChange = { viewModel.updateDownLux(it) },
                    onSwitchDelayChange = { viewModel.updateSwitchDelay(it) },
                    onResetDefaults = { viewModel.resetToDefaults() },
                    onSamplingIntervalChange = { viewModel.updateSamplingInterval(it) },
                    onPauseOnManualChange = { viewModel.updatePauseOnManual(it) },
                    onStartOnBootChange = { viewModel.updateStartOnBoot(it) },
                    onPowerSavePolicyChange = { viewModel.updatePowerSavePolicy(it) },
                    onPowerSaveSamplingIntervalChange = { viewModel.updatePowerSaveSamplingInterval(it) },
                    onTestLight = { viewModel.testSwitchDark(false) },
                    onTestDark = { viewModel.testSwitchDark(true) },
                    onLanguageChange = { lang ->
                        if (lang != currentLanguage) {
                            currentLanguage = lang
                            if (LocaleHelper.setAppLanguage(this, lang)) {
                                recreate()
                            }
                        }
                    },
                    onStopAndExit = { viewModel.stopAndExit { finishAndRemoveTask() } }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        currentLanguage = LocaleHelper.getSavedLanguage(this)
        viewModel.refreshSystemState()
    }
}
