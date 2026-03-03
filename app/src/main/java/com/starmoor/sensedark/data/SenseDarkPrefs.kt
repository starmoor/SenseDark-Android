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
    val upLux: Int = 25,
    val downLux: Int = 10,
    val switchDelaySec: Int = 2,
    val samplingIntervalSec: Int = 3,
    val pauseOnManual: Boolean = true,
    val startOnBoot: Boolean = true,
    val privilegeBackend: PrivilegeBackend = PrivilegeBackend.AUTO,
    val powerSavePolicy: PowerSavePolicy = PowerSavePolicy.SLOW_SAMPLING,
    val powerSaveSamplingIntervalSec: Int = 30
) {
    /** 统一钳制，防止异常配置或 downLux >= upLux 导致滞回失效 */
    fun sanitized(): SenseDarkPrefs {
        val safeUp = upLux.coerceIn(1, 100)
        val rawDown = downLux.coerceIn(0, 100)
        val safeDown = if (rawDown >= safeUp) (safeUp - 2).coerceAtLeast(0) else rawDown
        return copy(
            upLux = safeUp,
            downLux = safeDown,
            switchDelaySec = switchDelaySec.coerceIn(0, 15),
            samplingIntervalSec = samplingIntervalSec.coerceIn(1, 15),
            powerSaveSamplingIntervalSec = powerSaveSamplingIntervalSec.coerceIn(10, 60)
        )
    }
}
