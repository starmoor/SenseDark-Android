package com.starmoor.sensedark.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sensedark_prefs")

class PrefsRepository(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val UP_LUX = intPreferencesKey("up_lux")
        val DOWN_LUX = intPreferencesKey("down_lux")
        val SWITCH_DELAY_SEC = intPreferencesKey("switch_delay_sec")
        val SAMPLING_INTERVAL_SEC = intPreferencesKey("sampling_interval_sec")
        val PAUSE_ON_MANUAL = booleanPreferencesKey("pause_on_manual")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val PRIVILEGE_BACKEND = stringPreferencesKey("privilege_backend")
        val POWER_SAVE_POLICY = stringPreferencesKey("power_save_policy")
        val POWER_SAVE_SAMPLING_INTERVAL_SEC = intPreferencesKey("power_save_sampling_interval_sec")
        val FOREGROUND_SERVICE = booleanPreferencesKey("foreground_service")
    }

    val prefsFlow: Flow<SenseDarkPrefs> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> readPrefs(prefs).sanitized() }

    suspend fun updatePrefs(transform: (SenseDarkPrefs) -> SenseDarkPrefs) {
        context.dataStore.edit { mutablePrefs ->
            val current = readPrefs(mutablePrefs)
            val updated = transform(current).sanitized()
            mutablePrefs[Keys.ENABLED] = updated.enabled
            mutablePrefs[Keys.UP_LUX] = updated.upLux
            mutablePrefs[Keys.DOWN_LUX] = updated.downLux
            mutablePrefs[Keys.SWITCH_DELAY_SEC] = updated.switchDelaySec
            mutablePrefs[Keys.SAMPLING_INTERVAL_SEC] = updated.samplingIntervalSec
            mutablePrefs[Keys.PAUSE_ON_MANUAL] = updated.pauseOnManual
            mutablePrefs[Keys.START_ON_BOOT] = updated.startOnBoot
            mutablePrefs[Keys.PRIVILEGE_BACKEND] = updated.privilegeBackend.name
            mutablePrefs[Keys.POWER_SAVE_POLICY] = updated.powerSavePolicy.name
            mutablePrefs[Keys.POWER_SAVE_SAMPLING_INTERVAL_SEC] = updated.powerSaveSamplingIntervalSec
            mutablePrefs[Keys.FOREGROUND_SERVICE] = updated.foregroundService
        }
    }

    suspend fun setEnabled(enabled: Boolean) {
        updatePrefs { it.copy(enabled = enabled) }
    }

    private fun readPrefs(prefs: Preferences): SenseDarkPrefs {
        val backend = prefs[Keys.PRIVILEGE_BACKEND]
            ?.let { runCatching { PrivilegeBackend.valueOf(it) }.getOrNull() }
            ?: PrivilegeBackend.AUTO
        val powerSavePolicy = prefs[Keys.POWER_SAVE_POLICY]
            ?.let { runCatching { PowerSavePolicy.valueOf(it) }.getOrNull() }
            ?: PowerSavePolicy.KEEP_NORMAL

        return SenseDarkPrefs(
            enabled = prefs[Keys.ENABLED] ?: false,
            upLux = prefs[Keys.UP_LUX] ?: SenseDarkPrefs().upLux,
            downLux = prefs[Keys.DOWN_LUX] ?: SenseDarkPrefs().downLux,
            switchDelaySec = prefs[Keys.SWITCH_DELAY_SEC] ?: 2,
            samplingIntervalSec = prefs[Keys.SAMPLING_INTERVAL_SEC] ?: 3,
            pauseOnManual = prefs[Keys.PAUSE_ON_MANUAL] ?: true,
            startOnBoot = prefs[Keys.START_ON_BOOT] ?: true,
            privilegeBackend = backend,
            powerSavePolicy = powerSavePolicy,
            powerSaveSamplingIntervalSec = prefs[Keys.POWER_SAVE_SAMPLING_INTERVAL_SEC] ?: 30,
            foregroundService = prefs[Keys.FOREGROUND_SERVICE] ?: false
        )
    }
}
