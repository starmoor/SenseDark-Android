package com.starmoor.sensedark.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.starmoor.sensedark.BuildConfig
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.ActiveBackend
import com.starmoor.sensedark.data.AppLanguage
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
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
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

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val badgeContainer = if (snapshot.isDarkNow) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    }
                    val badgeContent = if (snapshot.isDarkNow) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeContainer,
                        border = BorderStroke(0.5.dp, badgeContent.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (snapshot.isDarkNow) R.drawable.ic_dark_mode else R.drawable.ic_light_mode
                                ),
                                contentDescription = null,
                                tint = badgeContent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (snapshot.isDarkNow) {
                                    stringResource(R.string.appearance_dark)
                                } else {
                                    stringResource(R.string.appearance_light)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = badgeContent
                            )
                        }
                    }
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
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
        ) {
            val maxScale = SenseDarkPrefs.MAX_UP_LUX.toFloat()
            val w = size.width
            val h = size.height
            val downX = (downLux.coerceIn(SenseDarkPrefs.MIN_DOWN_LUX, SenseDarkPrefs.MAX_DOWN_LUX) / maxScale) * w
            val upX = (upLux.coerceIn(SenseDarkPrefs.MIN_UP_LUX, SenseDarkPrefs.MAX_UP_LUX) / maxScale) * w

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
                val radius = h * 0.42f
                val luxX = ((liveLux.coerceIn(0f, maxScale) / maxScale) * w)
                    .coerceIn(radius, (w - radius).coerceAtLeast(radius))
                drawCircle(
                    color = indicatorColor,
                    radius = radius,
                    center = Offset(luxX, h / 2f)
                )
                drawCircle(
                    color = Color.White,
                    radius = radius,
                    center = Offset(luxX, h / 2f),
                    style = Stroke(width = 2.5f)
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
            Text("${SenseDarkPrefs.MAX_UP_LUX}+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BackendAndBackgroundCard(
    prefs: SenseDarkPrefs,
    snapshot: SenseDarkSnapshot,
    onPrivilegeBackendChange: (PrivilegeBackend) -> Unit,
    onForegroundServiceChange: (Boolean) -> Unit,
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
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

            CompactSegmentedSelector(
                options = listOf(
                    PrivilegeBackend.AUTO to R.string.backend_auto,
                    PrivilegeBackend.SHIZUKU to R.string.backend_shizuku,
                    PrivilegeBackend.ROOT to R.string.backend_root
                ),
                selected = prefs.privilegeBackend,
                onSelect = onPrivilegeBackendChange
            )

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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            SwitchSettingItem(
                title = stringResource(R.string.foreground_service_title),
                description = stringResource(R.string.foreground_service_desc),
                checked = prefs.foregroundService,
                onCheckedChange = onForegroundServiceChange
            )
        }
    }
}

@Composable
private fun ConfigurationCard(
    prefs: SenseDarkPrefs,
    onUpLuxChange: (Int) -> Unit,
    onDownLuxChange: (Int) -> Unit,
    onSwitchDelayChange: (Int) -> Unit,
    onResetDefaults: () -> Unit,
    onSamplingIntervalChange: (Int) -> Unit,
    onPauseOnManualChange: (Boolean) -> Unit,
    onStartOnBootChange: (Boolean) -> Unit,
    onPowerSavePolicyChange: (PowerSavePolicy) -> Unit,
    onPowerSaveSamplingIntervalChange: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SliderSettingItem(
                title = stringResource(R.string.light_threshold_title),
                valueLabel = stringResource(R.string.lux_format, prefs.upLux),
                description = stringResource(R.string.light_threshold_desc),
                iconRes = R.drawable.ic_light_mode,
                value = prefs.upLux.toFloat(),
                valueRange = SenseDarkPrefs.MIN_UP_LUX.toFloat()..SenseDarkPrefs.MAX_UP_LUX.toFloat(),
                steps = 0,
                numericInputRange = SenseDarkPrefs.MIN_UP_LUX..SenseDarkPrefs.MAX_UP_LUX,
                currentNumericValue = prefs.upLux,
                onValueChange = { onUpLuxChange(it.roundToInt()) }
            )

            HorizontalDivider(color = dividerColor)

            SliderSettingItem(
                title = stringResource(R.string.dark_threshold_title),
                valueLabel = stringResource(R.string.lux_format, prefs.downLux),
                description = stringResource(R.string.dark_threshold_desc),
                iconRes = R.drawable.ic_dark_mode,
                value = prefs.downLux.toFloat(),
                valueRange = SenseDarkPrefs.MIN_DOWN_LUX.toFloat()..SenseDarkPrefs.MAX_DOWN_LUX.toFloat(),
                steps = 0,
                numericInputRange = SenseDarkPrefs.MIN_DOWN_LUX..SenseDarkPrefs.MAX_DOWN_LUX,
                currentNumericValue = prefs.downLux,
                onValueChange = { onDownLuxChange(it.roundToInt()) }
            )

            HorizontalDivider(color = dividerColor)

            SliderSettingItem(
                title = stringResource(R.string.switch_delay_title),
                valueLabel = if (prefs.switchDelaySec == 0) {
                    stringResource(R.string.instant_label)
                } else {
                    stringResource(R.string.seconds_format, prefs.switchDelaySec)
                },
                description = stringResource(R.string.switch_delay_desc),
                iconRes = R.drawable.ic_timer,
                value = prefs.switchDelaySec.toFloat(),
                valueRange = 0f..15f,
                steps = 14,
                numericInputRange = 0..15,
                currentNumericValue = prefs.switchDelaySec,
                onValueChange = { onSwitchDelayChange(it.roundToInt()) }
            )

            HorizontalDivider(color = dividerColor)

            SliderSettingItem(
                title = stringResource(R.string.sampling_interval_title),
                valueLabel = stringResource(R.string.seconds_format, prefs.samplingIntervalSec),
                description = stringResource(R.string.sampling_interval_desc),
                iconRes = R.drawable.ic_sampling,
                value = prefs.samplingIntervalSec.toFloat(),
                valueRange = 1f..15f,
                steps = 13,
                numericInputRange = 1..15,
                currentNumericValue = prefs.samplingIntervalSec,
                onValueChange = { onSamplingIntervalChange(it.roundToInt()) }
            )

            HorizontalDivider(color = dividerColor)

            SwitchSettingItem(
                title = stringResource(R.string.pause_manual_title),
                description = stringResource(R.string.pause_manual_desc),
                checked = prefs.pauseOnManual,
                onCheckedChange = onPauseOnManualChange
            )

            HorizontalDivider(color = dividerColor)

            SwitchSettingItem(
                title = stringResource(R.string.start_on_boot_title),
                description = stringResource(R.string.start_on_boot_desc),
                checked = prefs.startOnBoot,
                onCheckedChange = onStartOnBootChange
            )

            HorizontalDivider(color = dividerColor)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_battery_saver),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.power_save_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                CompactSegmentedSelector(
                    options = listOf(
                        PowerSavePolicy.KEEP_NORMAL to R.string.power_save_keep_normal,
                        PowerSavePolicy.SLOW_SAMPLING to R.string.power_save_slow_sampling,
                        PowerSavePolicy.PAUSE to R.string.power_save_pause
                    ),
                    selected = prefs.powerSavePolicy,
                    onSelect = onPowerSavePolicyChange
                )
                if (prefs.powerSavePolicy == PowerSavePolicy.SLOW_SAMPLING) {
                    SliderSettingItem(
                        title = stringResource(R.string.power_save_interval_title),
                        valueLabel = stringResource(R.string.seconds_format, prefs.powerSaveSamplingIntervalSec),
                        description = stringResource(R.string.power_save_interval_desc),
                        iconRes = R.drawable.ic_sampling,
                        value = prefs.powerSaveSamplingIntervalSec.toFloat(),
                        valueRange = 10f..60f,
                        steps = 49,
                        numericInputRange = 10..60,
                        currentNumericValue = prefs.powerSaveSamplingIntervalSec,
                        onValueChange = { onPowerSaveSamplingIntervalChange(it.roundToInt()) }
                    )
                }
            }

            HorizontalDivider(color = dividerColor)

            var showResetConfirm by rememberSaveable { mutableStateOf(false) }
            TextButton(
                onClick = { showResetConfirm = true },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.reset_defaults_title))
            }
            if (showResetConfirm) {
                AlertDialog(
                    onDismissRequest = { showResetConfirm = false },
                    title = { Text(stringResource(R.string.reset_defaults_title)) },
                    text = { Text(stringResource(R.string.reset_defaults_message)) },
                    confirmButton = {
                        TextButton(onClick = {
                            showResetConfirm = false
                            onResetDefaults()
                        }) { Text(stringResource(R.string.reset_defaults_confirm)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResetConfirm = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderSettingItem(
    title: String,
    valueLabel: String,
    description: String,
    @DrawableRes iconRes: Int? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    numericInputRange: IntRange? = null,
    currentNumericValue: Int = value.roundToInt(),
    onValueChange: (Float) -> Unit
) {
    var showInputDialog by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    if (showInputDialog && numericInputRange != null) {
        var text by remember(currentNumericValue) { mutableStateOf(currentNumericValue.toString()) }
        AlertDialog(
            onDismissRequest = { showInputDialog = false },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { input ->
                            text = input.filter { it.isDigit() }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.input_range_hint,
                            numericInputRange.first,
                            numericInputRange.last
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = text.toIntOrNull()
                        if (parsed != null) {
                            onValueChange(parsed.coerceIn(numericInputRange.first, numericInputRange.last).toFloat())
                        }
                        showInputDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showInputDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_help_outline),
                    contentDescription = title,
                    tint = if (showHelp) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    },
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable { showHelp = !showHelp }
                        .padding(1.dp)
                )
            }
            if (numericInputRange != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showInputDialog = true }
                ) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            } else {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 28.dp) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                colors = SliderDefaults.colors(
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
        AnimatedVisibility(visible = showHelp) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun <T> CompactSegmentedSelector(
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEach { (option, labelRes) ->
                val isSelected = selected == option
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(option) }
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
                    )
                }
            }
        }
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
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
    onStopAndExit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.exit_card_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.exit_card_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                Text(
                    text = githubUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        }
    )
}

@Composable
private fun LanguageDialog(
    currentLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        AppLanguage.SYSTEM to R.string.language_system,
        AppLanguage.ZH_CN to R.string.language_zh_cn,
        AppLanguage.RU to R.string.language_ru,
        AppLanguage.EN to R.string.language_en
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_language_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (language, labelRes) ->
                    val selected = language == currentLanguage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(language) }
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
