package com.starmoor.sensedark.ui

import android.content.Intent
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.AppLanguage
import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.PrivilegeBackend
import com.starmoor.sensedark.data.SenseDarkPrefs
import com.starmoor.sensedark.data.SenseDarkSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SenseDarkScreen(
    prefs: SenseDarkPrefs,
    snapshot: SenseDarkSnapshot,
    currentLanguage: AppLanguage,
    showScheduleConflictDialog: Boolean,
    onMasterToggle: (Boolean) -> Unit,
    onConfirmTakeover: () -> Unit,
    onDismissConflictDialog: () -> Unit,
    onRetakeControl: () -> Unit,
    onResumeManual: () -> Unit,
    onRequestRoot: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPrivilegeBackendChange: (PrivilegeBackend) -> Unit,
    onForegroundServiceChange: (Boolean) -> Unit,
    onOptimizeBackground: () -> Unit,
    onUpLuxChange: (Int) -> Unit,
    onDownLuxChange: (Int) -> Unit,
    onSwitchDelayChange: (Int) -> Unit,
    onResetDefaults: () -> Unit,
    onSamplingIntervalChange: (Int) -> Unit,
    onPauseOnManualChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onPowerSavePolicyChange: (PowerSavePolicy) -> Unit,
    onPowerSaveSamplingIntervalChange: (Int) -> Unit,
    onTestLight: () -> Unit,
    onTestDark: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onStopAndExit: () -> Unit
) {
    val context = LocalContext.current
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }

    if (showScheduleConflictDialog) {
        AlertDialog(
            onDismissRequest = onDismissConflictDialog,
            title = { Text(stringResource(R.string.dialog_schedule_conflict_title)) },
            text = { Text(stringResource(R.string.dialog_schedule_conflict_body)) },
            confirmButton = {
                Button(onClick = onConfirmTakeover) {
                    Text(stringResource(R.string.dialog_confirm_takeover))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConflictDialog) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showLanguageDialog) {
        LanguageDialog(
            currentLanguage = currentLanguage,
            onSelect = { lang ->
                showLanguageDialog = false
                onLanguageChange(lang)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { showLanguageDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_language),
                            contentDescription = stringResource(R.string.action_language)
                        )
                    }
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.action_about)
                        )
                    }
                    IconButton(onClick = {
                        val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_display_settings),
                            contentDescription = stringResource(R.string.action_display_settings)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val parentContext = rememberCompositionContext()
        val currentPrefs by rememberUpdatedState(prefs)
        val currentSnapshot by rememberUpdatedState(snapshot)

        // Wrap Compose content in a native ScrollView so legacy ROM scroll-capture
        // services (e.g. Android 9 / MIUI 11) detect a scrollable View in the hierarchy.
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            factory = { ctx ->
                ScrollView(ctx).apply {
                    overScrollMode = View.OVER_SCROLL_ALWAYS
                    val composeView = ComposeView(ctx).apply {
                        setParentCompositionContext(parentContext)
                        setViewCompositionStrategy(
                            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                        )
                        setContent {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HeroStatusCard(
                                    prefs = currentPrefs,
                                    snapshot = currentSnapshot,
                                    onMasterToggle = onMasterToggle,
                                    onRetakeControl = onRetakeControl,
                                    onResumeManual = onResumeManual
                                )

                                ConfigurationCard(
                                    prefs = currentPrefs,
                                    onUpLuxChange = onUpLuxChange,
                                    onDownLuxChange = onDownLuxChange,
                                    onSwitchDelayChange = onSwitchDelayChange,
                                    onResetDefaults = onResetDefaults,
                                    onSamplingIntervalChange = onSamplingIntervalChange,
                                    onPauseOnManualChange = onPauseOnManualChange,
                                    onStartOnBootChange = onStartOnBootChange,
                                    onPowerSavePolicyChange = onPowerSavePolicyChange,
                                    onPowerSaveSamplingIntervalChange = onPowerSaveSamplingIntervalChange
                                )

                                BackendAndBackgroundCard(
                                    prefs = currentPrefs,
                                    snapshot = currentSnapshot,
                                    onPrivilegeBackendChange = onPrivilegeBackendChange,
                                    onForegroundServiceChange = onForegroundServiceChange,
                                    onRequestShizuku = onRequestShizuku,
                                    onRequestRoot = onRequestRoot,
                                    onOptimizeBackground = onOptimizeBackground
                                )

                                BackgroundAndExitCard(
                                    onStopAndExit = onStopAndExit
                                )

                                DiagnosticsCard(
                                    snapshot = currentSnapshot,
                                    onTestLight = onTestLight,
                                    onTestDark = onTestDark
                                )

                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
                    addView(
                        composeView,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
            }
        )
    }
}
