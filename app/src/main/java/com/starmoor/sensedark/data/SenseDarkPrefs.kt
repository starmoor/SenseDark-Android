package com.starmoor.sensedark.data

enum class PrivilegeBackend {
    AUTO,
    SHIZUKU,
    ROOT
}

enum class PowerSavePolicy {
    KEEP_NORMAL,
    SLOW_SAMPLING,
    PAUSE
}

data class SenseDarkPrefs(
    val enabled: Boolean = false,
    val upLux: Int = 130,
    val downLux: Int = 20,
    val switchDelaySec: Int = 2,
    val samplingIntervalSec: Int = 3,
    val pauseOnManual: Boolean = true,
    val startOnBoot: Boolean = true,
    val privilegeBackend: PrivilegeBackend = PrivilegeBackend.AUTO,
    val powerSavePolicy: PowerSavePolicy = PowerSavePolicy.KEEP_NORMAL,
    val powerSaveSamplingIntervalSec: Int = 30,
    val foregroundService: Boolean = false
) {
    /** 统一钳制，防止异常配置或 downLux >= upLux 导致滞回失效 */
    fun sanitized(): SenseDarkPrefs {
        val safeUp = upLux.coerceIn(MIN_UP_LUX, MAX_UP_LUX)
        val rawDown = downLux.coerceIn(MIN_DOWN_LUX, MAX_DOWN_LUX)
        val safeDown = if (rawDown >= safeUp) {
            (safeUp - MIN_LUX_GAP).coerceAtLeast(MIN_DOWN_LUX)
        } else {
            rawDown
        }
        return copy(
            upLux = safeUp,
            downLux = safeDown,
            switchDelaySec = switchDelaySec.coerceIn(0, 15),
            samplingIntervalSec = samplingIntervalSec.coerceIn(1, 15),
            powerSaveSamplingIntervalSec = powerSaveSamplingIntervalSec.coerceIn(10, 60)
        )
    }

    companion object {
        const val MIN_UP_LUX = 1
        const val MAX_UP_LUX = 300
        const val MIN_DOWN_LUX = 0
        const val MAX_DOWN_LUX = 50
        const val MIN_LUX_GAP = 1
    }
}
