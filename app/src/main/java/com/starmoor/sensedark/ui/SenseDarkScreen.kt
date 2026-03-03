package com.starmoor.sensedark.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.starmoor.sensedark.BuildConfig
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.ActiveBackend
import com.starmoor.sensedark.data.DiagnosticEvent
import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.PrivilegeBackend
import com.starmoor.sensedark.data.RootStatus
import com.starmoor.sensedark.data.SenseDarkPrefs
import com.starmoor.sensedark.data.SenseDarkSnapshot
import com.starmoor.sensedark.data.ShizukuStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SenseDarkScreen(
    prefs: SenseDarkPrefs,
    snapshot: SenseDarkSnapshot,
    showScheduleConflictDialog: Boolean,
    onMasterToggle: (Boolean) -> Unit,
    onConfirmTakeover: () -> Unit,
    onDismissConflictDialog: () -> Unit,
    onRetakeControl: () -> Unit,
    onResumeManual: () -> Unit,
    onRequestRoot: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPrivilegeBackendChange: (PrivilegeBackend) -> Unit,
    onOptimizeBackground: () -> Unit,
    onUpLuxChange: (Int) -> Unit,
    onDownLuxChange: (Int) -> Unit,
    onSwitchDelayChange: (Int) -> Unit,
    onSamplingIntervalChange: (Int) -> Unit,
    onPauseOnManualChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onPowerSavePolicyChange: (PowerSavePolicy) -> Unit,
    onPowerSaveSamplingIntervalChange: (Int) -> Unit,
    onTestLight: () -> Unit,
    onTestDark: () -> Unit,
    onStopAndExit: () -> Unit
) {
    val context = LocalContext.current
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HeroStatusCard(
                prefs = prefs,
                snapshot = snapshot,
                onMasterToggle = onMasterToggle,
                onRetakeControl = onRetakeControl,
                onResumeManual = onResumeManual
            )

            BackendAndBackgroundCard(
                prefs = prefs,
                snapshot = snapshot,
                onPrivilegeBackendChange = onPrivilegeBackendChange,
                onRequestShizuku = onRequestShizuku,
                onRequestRoot = onRequestRoot,
                onOptimizeBackground = onOptimizeBackground
            )

            ConfigurationCard(
                prefs = prefs,
                onUpLuxChange = onUpLuxChange,
                onDownLuxChange = onDownLuxChange,
                onSwitchDelayChange = onSwitchDelayChange,
                onSamplingIntervalChange = onSamplingIntervalChange,
                onPauseOnManualChange = onPauseOnManualChange,
                onStartOnBootChange = onStartOnBootChange,
                onPowerSavePolicyChange = onPowerSavePolicyChange,
                onPowerSaveSamplingIntervalChange = onPowerSaveSamplingIntervalChange
            )

            DiagnosticsCard(
                snapshot = snapshot,
                onTestLight = onTestLight,
                onTestDark = onTestDark
            )

            BackgroundAndExitCard(
                onOpenAbout = { showAboutDialog = true },
                onStopAndExit = onStopAndExit
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HeroStatusCard(
    prefs: SenseDarkPrefs,
    snapshot: SenseDarkSnapshot,
    onMasterToggle: (Boolean) -> Unit,
    onRetakeControl: () -> Unit,
    onResumeManual: () -> Unit
) {
    val (statusText, dotColor) = when {
        !snapshot.sensorAvailable -> stringResource(R.string.status_no_sensor) to MaterialTheme.colorScheme.error
        !prefs.enabled -> stringResource(R.string.status_disabled) to MaterialTheme.colorScheme.outline
        snapshot.yieldedToSystemSchedule -> stringResource(R.string.status_yielded_schedule) to MaterialTheme.colorScheme.tertiary
        snapshot.pausedByPowerSave -> stringResource(R.string.status_paused_power_save) to Color(0xFFE09F3E)
        snapshot.pausedByManual -> stringResource(R.string.status_paused_manual) to Color(0xFFE09F3E)
        else -> stringResource(R.string.status_active) to Color(0xFF2E9E5B)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Switch(
                    checked = prefs.enabled,
                    onCheckedChange = onMasterToggle,
                    enabled = snapshot.sensorAvailable
                )
            }

            if (prefs.enabled && snapshot.yieldedToSystemSchedule) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.yielded_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(onClick = onRetakeControl) {
                            Text(stringResource(R.string.action_retake_control))
                        }
                    }
                }
            } else if (prefs.enabled && snapshot.pausedByManual) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(onClick = onResumeManual) {
                        Text(stringResource(R.string.action_resume_now))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.current_lux),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val luxText = snapshot.liveLux?.let {
                        stringResource(R.string.lux_format, it.roundToInt())
                    } ?: stringResource(R.string.lux_placeholder)
                    Text(
                        text = luxText,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = if (snapshot.isDarkNow) {
                                    stringResource(R.string.appearance_dark)
                                } else {
                                    stringResource(R.string.appearance_light)
                                }
                            )
                        }
                    )
                    val pending = snapshot.pendingTargetDark
                    if (pending != null) {
                        Text(
                            text = if (pending) {
                                stringResource(R.string.pending_to_dark)
                            } else {
                                stringResource(R.string.pending_to_light)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (snapshot.powerSaveActive) {
                        Text(
                            text = stringResource(R.string.power_save_active_chip),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            HysteresisBar(
                downLux = prefs.downLux,
                upLux = prefs.upLux,
                liveLux = snapshot.liveLux
            )
        }
    }
}

@Composable
private fun HysteresisBar(
    downLux: Int,
    upLux: Int,
    liveLux: Float?
) {
    val darkZoneColor = Color(0xFF1D274F)
    val bufferZoneColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
    val lightZoneColor = Color(0xFFE7C96B)
    val indicatorColor = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
        ) {
            val w = size.width
            val h = size.height
            val downX = (downLux.coerceIn(0, 100) / 100f) * w
            val upX = (upLux.coerceIn(1, 100) / 100f) * w

            drawRect(color = darkZoneColor, topLeft = Offset.Zero, size = Size(downX, h))
            drawRect(
                color = bufferZoneColor,
                topLeft = Offset(downX, 0f),
                size = Size((upX - downX).coerceAtLeast(0f), h)
            )
            drawRect(
                color = lightZoneColor,
                topLeft = Offset(upX, 0f),
                size = Size((w - upX).coerceAtLeast(0f), h)
            )

            if (liveLux != null) {
                val luxX = (liveLux.coerceIn(0f, 100f) / 100f) * w
                drawLine(
                    color = indicatorColor,
                    start = Offset(luxX, 0f),
                    end = Offset(luxX, h),
                    strokeWidth = 6f
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "≤$downLux  |  ≥$upLux",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("100+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BackendAndBackgroundCard(
    prefs: SenseDarkPrefs,
    snapshot: SenseDarkSnapshot,
    onPrivilegeBackendChange: (PrivilegeBackend) -> Unit,
    onRequestShizuku: () -> Unit,
    onRequestRoot: () -> Unit,
    onOptimizeBackground: () -> Unit
) {
    val activeLabel = when (snapshot.activeBackend) {
        ActiveBackend.SHIZUKU -> stringResource(R.string.backend_active_shizuku)
        ActiveBackend.ROOT -> stringResource(R.string.backend_active_root)
        ActiveBackend.NONE -> stringResource(R.string.backend_active_none)
    }
    val shizukuLabel = when (snapshot.shizukuStatus) {
        ShizukuStatus.GRANTED -> stringResource(R.string.shizuku_status_granted)
        ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_status_permission_required)
        ShizukuStatus.NOT_RUNNING -> stringResource(R.string.shizuku_status_not_running)
        ShizukuStatus.DENIED -> stringResource(R.string.shizuku_status_denied)
        ShizukuStatus.UNKNOWN -> stringResource(R.string.shizuku_status_unknown)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.backend_card_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = activeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (snapshot.activeBackend == ActiveBackend.NONE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    PrivilegeBackend.AUTO to R.string.backend_auto,
                    PrivilegeBackend.SHIZUKU to R.string.backend_shizuku,
                    PrivilegeBackend.ROOT to R.string.backend_root
                ).forEach { (backend, labelRes) ->
                    FilterChip(
                        selected = prefs.privilegeBackend == backend,
                        onClick = { onPrivilegeBackendChange(backend) },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            if (snapshot.activeBackend == ActiveBackend.NONE) {
                Text(
                    text = shizukuLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (prefs.privilegeBackend != PrivilegeBackend.ROOT) {
                        FilledTonalButton(
                            onClick = onRequestShizuku,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.btn_request_shizuku))
                        }
                    }
                    if (prefs.privilegeBackend != PrivilegeBackend.SHIZUKU) {
                        OutlinedButton(
                            onClick = onRequestRoot,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.action_grant_root))
                        }
                    }
                }
            } else if (!snapshot.backgroundOptimized) {
                Text(
                    text = stringResource(R.string.bg_optimize_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(onClick = onOptimizeBackground) {
                    Text(stringResource(R.string.action_optimize_bg))
                }
            } else {
                Text(
                    text = stringResource(R.string.root_ready_compact),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ConfigurationCard(
    prefs: SenseDarkPrefs,
    onUpLuxChange: (Int) -> Unit,
    onDownLuxChange: (Int) -> Unit,
    onSwitchDelayChange: (Int) -> Unit,
    onSamplingIntervalChange: (Int) -> Unit,
    onPauseOnManualChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onPowerSavePolicyChange: (PowerSavePolicy) -> Unit,
    onPowerSaveSamplingIntervalChange: (Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SliderSettingItem(
                title = stringResource(R.string.light_threshold_title),
                valueLabel = stringResource(R.string.lux_format, prefs.upLux),
                description = stringResource(R.string.light_threshold_desc),
                value = prefs.upLux.toFloat(),
                valueRange = 1f..100f,
                steps = 98,
                onValueChange = { onUpLuxChange(it.roundToInt()) }
            )

            HorizontalDivider()

            SliderSettingItem(
                title = stringResource(R.string.dark_threshold_title),
                valueLabel = stringResource(R.string.lux_format, prefs.downLux),
                description = stringResource(R.string.dark_threshold_desc),
                value = prefs.downLux.toFloat(),
                valueRange = 0f..100f,
                steps = 99,
                onValueChange = { onDownLuxChange(it.roundToInt()) }
            )

            HorizontalDivider()

            SliderSettingItem(
                title = stringResource(R.string.switch_delay_title),
                valueLabel = if (prefs.switchDelaySec == 0) {
                    stringResource(R.string.instant_label)
                } else {
                    stringResource(R.string.seconds_format, prefs.switchDelaySec)
                },
                description = stringResource(R.string.switch_delay_desc),
                value = prefs.switchDelaySec.toFloat(),
                valueRange = 0f..15f,
                steps = 14,
                onValueChange = { onSwitchDelayChange(it.roundToInt()) }
            )

            HorizontalDivider()

            SliderSettingItem(
                title = stringResource(R.string.sampling_interval_title),
                valueLabel = stringResource(R.string.seconds_format, prefs.samplingIntervalSec),
                description = stringResource(R.string.sampling_interval_desc),
                value = prefs.samplingIntervalSec.toFloat(),
                valueRange = 1f..15f,
                steps = 13,
                onValueChange = { onSamplingIntervalChange(it.roundToInt()) }
            )

            HorizontalDivider()

            SwitchSettingItem(
                title = stringResource(R.string.pause_manual_title),
                description = stringResource(R.string.pause_manual_desc),
                checked = prefs.pauseOnManual,
                onCheckedChange = onPauseOnManualChange
            )

            HorizontalDivider()

            SwitchSettingItem(
                title = stringResource(R.string.start_on_boot_title),
                description = stringResource(R.string.start_on_boot_desc),
                checked = prefs.startOnBoot,
                onCheckedChange = onStartOnBootChange
            )

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.power_save_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        PowerSavePolicy.KEEP_NORMAL to R.string.power_save_keep_normal,
                        PowerSavePolicy.SLOW_SAMPLING to R.string.power_save_slow_sampling,
                        PowerSavePolicy.PAUSE to R.string.power_save_pause
                    ).forEach { (policy, labelRes) ->
                        FilterChip(
                            selected = prefs.powerSavePolicy == policy,
                            onClick = { onPowerSavePolicyChange(policy) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                if (prefs.powerSavePolicy == PowerSavePolicy.SLOW_SAMPLING) {
                    SliderSettingItem(
                        title = stringResource(R.string.power_save_interval_title),
                        valueLabel = stringResource(R.string.seconds_format, prefs.powerSaveSamplingIntervalSec),
                        description = stringResource(R.string.power_save_interval_desc),
                        value = prefs.powerSaveSamplingIntervalSec.toFloat(),
                        valueRange = 10f..60f,
                        steps = 49,
                        onValueChange = { onPowerSaveSamplingIntervalChange(it.roundToInt()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderSettingItem(
    title: String,
    valueLabel: String,
    description: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SwitchSettingItem(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DiagnosticsCard(
    snapshot: SenseDarkSnapshot,
    onTestLight: () -> Unit,
    onTestDark: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.diagnostics_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Icon(
                    painter = painterResource(
                        if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                    ),
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestLight,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.test_switch_light))
                        }
                        OutlinedButton(
                            onClick = onTestDark,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.test_switch_dark))
                        }
                    }

                    snapshot.lastError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    if (snapshot.recentLogs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.recent_logs_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            snapshot.recentLogs.forEach { event: DiagnosticEvent ->
                                val ts = timeFormatter.format(Date(event.timestampMs))
                                Text(
                                    text = "$ts  ${event.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundAndExitCard(
    onOpenAbout: () -> Unit,
    onStopAndExit: () -> Unit
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.exit_card_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.notif_silent_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.exit_card_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.btn_notification_settings))
                }
                OutlinedButton(
                    onClick = onOpenAbout,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_about))
                }
            }
            FilledTonalButton(
                onClick = onStopAndExit,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.btn_stop_and_exit))
            }
        }
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val githubUrl = "https://github.com/starmoor/SenseDark"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        R.string.about_version_label,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "${stringResource(R.string.about_package_label)}: ${BuildConfig.APPLICATION_ID}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.about_summary),
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.about_github_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(githubUrl, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        }
    )
}
