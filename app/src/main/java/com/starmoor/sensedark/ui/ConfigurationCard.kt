package com.starmoor.sensedark.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.SenseDarkPrefs
import kotlin.math.roundToInt

@Composable
internal fun ConfigurationCard(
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
