package com.starmoor.sensedark.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.ActiveBackend
import com.starmoor.sensedark.data.PrivilegeBackend
import com.starmoor.sensedark.data.SenseDarkPrefs
import com.starmoor.sensedark.data.SenseDarkSnapshot
import com.starmoor.sensedark.data.ShizukuStatus
import kotlin.math.roundToInt

@Composable
internal fun HeroStatusCard(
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
internal fun HysteresisBar(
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
internal fun BackendAndBackgroundCard(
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
internal fun BackgroundAndExitCard(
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
