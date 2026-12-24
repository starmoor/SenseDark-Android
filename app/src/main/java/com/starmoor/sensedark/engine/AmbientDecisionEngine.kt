package com.starmoor.sensedark.engine

import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.SenseDarkPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 纯 Kotlin 环境光自动深浅色决策状态机（无任何 android.* 依赖）。
 */
class AmbientDecisionEngine(
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onSensorControl: (running: Boolean, intervalSec: Int) -> Unit,
    private val onSwitchDarkMode: suspend (targetDark: Boolean) -> Result<Unit>,
    private val onStateChanged: (EngineState) -> Unit = {},
    private val onLog: (timestampMs: Long, message: String) -> Unit = { _, _ -> }
) {
    data class EngineState(
        val prefs: SenseDarkPrefs = SenseDarkPrefs(),
        val sensorActive: Boolean = false,
        val liveLux: Float? = null,
        val isDarkNow: Boolean = false,
        val pausedByManual: Boolean = false,
        val pausedByPowerSave: Boolean = false,
        val powerSaveActive: Boolean = false,
        val yieldedToSystemSchedule: Boolean = false,
        val systemScheduleActive: Boolean = false,
        val screenOff: Boolean = false,
        val pendingTargetDark: Boolean? = null
    )

    data class EngineMetrics(
        val alsCallbacks: Long = 0L,
        val alsThrottled: Long = 0L,
        val alsWhileScreenOff: Long = 0L,
        val switchToDark: Long = 0L,
        val switchToLight: Long = 0L,
        val sensorStarts: Long = 0L,
        val sensorStops: Long = 0L,
        val uptimeMs: Long = 0L
    )

    private data class SelfSwitchWindow(
        val targetDark: Boolean,
        val expiresAtMs: Long
    )

    var state: EngineState = EngineState()
        private set

    private val createdAtMs: Long = clockMs()
    private var metricAlsCallbacks: Long = 0L
    private var metricAlsThrottled: Long = 0L
    private var metricAlsWhileScreenOff: Long = 0L
    private var metricSwitchToDark: Long = 0L
    private var metricSwitchToLight: Long = 0L
    private var metricSensorStarts: Long = 0L
    private var metricSensorStops: Long = 0L

    fun metricsSnapshot(): EngineMetrics = EngineMetrics(
        alsCallbacks = metricAlsCallbacks,
        alsThrottled = metricAlsThrottled,
        alsWhileScreenOff = metricAlsWhileScreenOff,
        switchToDark = metricSwitchToDark,
        switchToLight = metricSwitchToLight,
        sensorStarts = metricSensorStarts,
        sensorStops = metricSensorStops,
        uptimeMs = (clockMs() - createdAtMs).coerceAtLeast(0L)
    )

    private var activeSensorIntervalSec: Int = -1
    private var lastEvaluateAtMs: Long? = null
    private var throttleJob: Job? = null
    private var debounceJob: Job? = null
    private var selfSwitchWindow: SelfSwitchWindow? = null
    private var retakeProtectionUntilMs: Long = Long.MIN_VALUE

    fun syncInitialSystemState(
        isDarkNow: Boolean,
        screenOff: Boolean,
        systemScheduleActive: Boolean,
        powerSaveActive: Boolean = false
    ) {
        state = state.copy(
            isDarkNow = isDarkNow,
            screenOff = screenOff,
            systemScheduleActive = systemScheduleActive,
            powerSaveActive = powerSaveActive,
            pausedByPowerSave = isPausedByPowerSave(state.prefs, powerSaveActive)
        )
        publishState()
    }

    fun onPrefsUpdated(newPrefs: SenseDarkPrefs) {
        val clean = newPrefs.sanitized()
        val wasEnabled = state.prefs.enabled
        val thresholdsChanged = state.prefs.upLux != clean.upLux || state.prefs.downLux != clean.downLux
        val oldEffectiveInterval = effectiveSamplingIntervalSec(state.prefs, state.powerSaveActive)
        val newEffectiveInterval = effectiveSamplingIntervalSec(clean, state.powerSaveActive)
        val intervalChanged = oldEffectiveInterval != newEffectiveInterval

        var nextPaused = state.pausedByManual
        var nextYielded = state.yieldedToSystemSchedule
        var nextScheduleActive = state.systemScheduleActive
        var needTakeover = false

        if (!wasEnabled && clean.enabled) {
            nextPaused = false
            nextYielded = false
            lastEvaluateAtMs = null
            if (nextScheduleActive) {
                nextScheduleActive = false
                needTakeover = true
                retakeProtectionUntilMs = clockMs() + SELF_SWITCH_WINDOW_MS
            }
        }

        val nextPausedByPowerSave = isPausedByPowerSave(clean, state.powerSaveActive)

        cancelDebounce()
        if (!clean.enabled || nextPausedByPowerSave) {
            cancelThrottle()
            if (!clean.enabled) {
                nextPaused = false
            }
        }

        state = state.copy(
            prefs = clean,
            pausedByManual = nextPaused,
            pausedByPowerSave = nextPausedByPowerSave,
            yieldedToSystemSchedule = nextYielded,
            systemScheduleActive = nextScheduleActive,
            pendingTargetDark = null
        )

        if (needTakeover) {
            triggerSwitch(state.isDarkNow, "takeover from system schedule")
        }

        reconcileSensor(forceRestart = intervalChanged)
        publishState()

        if (thresholdsChanged && canAutoSwitch()) {
            val latest = state.liveLux
            if (latest != null) {
                lastEvaluateAtMs = null
                evaluate(latest)
            }
        }
    }

    fun onRawLux(lux: Float) {
        metricAlsCallbacks++
        if (state.screenOff) {
            metricAlsWhileScreenOff++
            return
        }
        if (!state.prefs.enabled || state.yieldedToSystemSchedule || state.pausedByPowerSave) {
            return
        }

        state = state.copy(liveLux = lux)
        publishState()

        if (state.pausedByManual) {
            return
        }

        // 防抖期间若光线回落至阈值内侧（如短暂遮挡恢复），立即取消防抖，
        // 避免 switchDelaySec < samplingIntervalSec 时因节流未重评估而误切。
        val pendingDark = state.pendingTargetDark
        if (pendingDark != null && !matchesThreshold(lux, pendingDark, state.prefs)) {
            cancelDebounce()
            state = state.copy(pendingTargetDark = null)
            publishState()
        }

        val now = clockMs()
        val intervalMs = effectiveSamplingIntervalSec(state.prefs, state.powerSaveActive) * 1000L
        val elapsed = lastEvaluateAtMs?.let { now - it } ?: intervalMs

        if (elapsed >= intervalMs) {
            cancelThrottle()
            lastEvaluateAtMs = now
            evaluate(lux)
        } else {
            metricAlsThrottled++
            if (throttleJob?.isActive != true) {
                val remainingMs = (intervalMs - elapsed).coerceAtLeast(0L)
                throttleJob = scope.launch {
                    delay(remainingMs)
                    lastEvaluateAtMs = clockMs()
                    val latest = state.liveLux
                    if (latest != null && canAutoSwitch()) {
                        evaluate(latest)
                    }
                }
            }
        }
    }

    fun onPowerSaveChanged(active: Boolean) {
        if (state.powerSaveActive == active) return
        val nextPaused = isPausedByPowerSave(state.prefs, active)
        if (nextPaused) {
            cancelDebounce()
            cancelThrottle()
            state = state.copy(
                powerSaveActive = true,
                pausedByPowerSave = true,
                pendingTargetDark = null
            )
            reconcileSensor()
            publishState()
            log("Power save enabled -> paused")
            return
        }

        val wasPaused = state.pausedByPowerSave
        if (wasPaused) {
            lastEvaluateAtMs = null
        }
        state = state.copy(
            powerSaveActive = active,
            pausedByPowerSave = false
        )
        reconcileSensor()
        publishState()
        if (wasPaused) {
            log("Power save disabled -> resumed")
        }
    }

    fun onScreenOff() {
        if (state.screenOff) return
        cancelDebounce()
        cancelThrottle()
        state = state.copy(screenOff = true, pendingTargetDark = null)
        reconcileSensor()
        publishState()
        log("Screen off -> sensor stopped")
    }

    fun onUnlocked() {
        val wasScreenOff = state.screenOff
        val wasPaused = state.pausedByManual
        lastEvaluateAtMs = null
        state = state.copy(
            screenOff = false,
            pausedByManual = false
        )
        reconcileSensor()
        publishState()
        if (wasScreenOff || wasPaused) {
            log("Unlocked -> resumed=${!state.yieldedToSystemSchedule}")
        }
    }

    fun onManualResume() {
        if (!state.pausedByManual) return
        lastEvaluateAtMs = null
        state = state.copy(pausedByManual = false)
        publishState()
        log("Manual resume requested")
        val latest = state.liveLux
        if (latest != null && canAutoSwitch()) {
            evaluate(latest)
        }
    }

    fun onSystemScheduleDetected(active: Boolean) {
        if (active && clockMs() <= retakeProtectionUntilMs) {
            return
        }
        if (!active) {
            state = state.copy(systemScheduleActive = false)
            publishState()
            return
        }

        val shouldYield = state.prefs.enabled
        if (shouldYield) {
            cancelDebounce()
            cancelThrottle()
        }
        state = state.copy(
            systemScheduleActive = true,
            yieldedToSystemSchedule = state.yieldedToSystemSchedule || shouldYield,
            pendingTargetDark = if (shouldYield) null else state.pendingTargetDark
        )
        if (shouldYield) {
            reconcileSensor()
            log("System schedule enabled -> yielded control")
        }
        publishState()
    }

    fun onRetakeFromSystemSchedule() {
        val wasScheduleActive = state.systemScheduleActive
        lastEvaluateAtMs = null
        if (wasScheduleActive) {
            retakeProtectionUntilMs = clockMs() + SELF_SWITCH_WINDOW_MS
        }
        state = state.copy(
            yieldedToSystemSchedule = false,
            pausedByManual = false,
            systemScheduleActive = false
        )
        if (wasScheduleActive) {
            triggerSwitch(state.isDarkNow, "retake from system schedule")
        }
        reconcileSensor()
        publishState()
        log("Retook control from system schedule")
    }

    fun onSystemDarkChanged(newIsDark: Boolean) {
        if (newIsDark == state.isDarkNow) {
            return
        }

        val pending = state.pendingTargetDark
        if (pending == newIsDark) {
            cancelDebounce()
        }

        val window = selfSwitchWindow
        val isSelfSwitch = window != null &&
            clockMs() <= window.expiresAtMs &&
            window.targetDark == newIsDark

        if (isSelfSwitch) {
            selfSwitchWindow = null
            state = state.copy(
                isDarkNow = newIsDark,
                pendingTargetDark = if (pending == newIsDark) null else pending
            )
            publishState()
            return
        }

        val shouldPause = state.prefs.enabled &&
            state.prefs.pauseOnManual &&
            !state.pausedByManual &&
            !state.yieldedToSystemSchedule &&
            !state.screenOff

        if (shouldPause) {
            cancelDebounce()
            cancelThrottle()
            state = state.copy(
                isDarkNow = newIsDark,
                pausedByManual = true,
                pendingTargetDark = null
            )
            log("Manual switch detected -> paused until unlock")
        } else {
            state = state.copy(
                isDarkNow = newIsDark,
                pendingTargetDark = if (pending == newIsDark) null else pending
            )
        }
        publishState()
    }

    /** 记录测试按钮触发的自身切换，避免诊断测试误触发手动暂停 */
    fun registerExternalSelfSwitch(targetDark: Boolean) {
        selfSwitchWindow = SelfSwitchWindow(targetDark, clockMs() + SELF_SWITCH_WINDOW_MS)
    }

    fun stop() {
        cancelDebounce()
        cancelThrottle()
        if (state.sensorActive) {
            state = state.copy(sensorActive = false, pendingTargetDark = null)
            activeSensorIntervalSec = -1
            metricSensorStops++
            onSensorControl(false, state.prefs.samplingIntervalSec)
            publishState()
        }
    }

    private fun evaluate(lux: Float) {
        if (!canAutoSwitch()) return

        val prefs = state.prefs
        val wantDark: Boolean? = when {
            lux >= prefs.upLux && state.isDarkNow -> false
            lux <= prefs.downLux && !state.isDarkNow -> true
            else -> null
        }

        if (wantDark == null) {
            if (debounceJob != null || state.pendingTargetDark != null) {
                cancelDebounce()
                state = state.copy(pendingTargetDark = null)
                publishState()
            }
            return
        }

        val activeWindow = selfSwitchWindow
        if (activeWindow != null && clockMs() <= activeWindow.expiresAtMs && activeWindow.targetDark == wantDark) {
            return
        }

        if (wantDark == state.pendingTargetDark && debounceJob?.isActive == true) {
            return
        }

        cancelDebounce()
        if (prefs.switchDelaySec == 0) {
            state = state.copy(pendingTargetDark = null)
            publishState()
            triggerSwitch(wantDark, "lux=${lux.toInt()}")
        } else {
            state = state.copy(pendingTargetDark = wantDark)
            publishState()
            val delayMs = prefs.switchDelaySec * 1000L
            debounceJob = scope.launch {
                delay(delayMs)
                state = state.copy(pendingTargetDark = null)
                publishState()
                val latest = state.liveLux ?: lux
                if (canAutoSwitch() && state.isDarkNow != wantDark && matchesThreshold(latest, wantDark, state.prefs)) {
                    triggerSwitch(wantDark, "lux=${latest.toInt()}")
                }
            }
        }
    }

    private fun triggerSwitch(targetDark: Boolean, reason: String) {
        selfSwitchWindow = SelfSwitchWindow(targetDark, clockMs() + SELF_SWITCH_WINDOW_MS)
        val modeLabel = if (targetDark) "dark" else "light"
        scope.launch {
            val result = onSwitchDarkMode(targetDark)
            if (result.isFailure) {
                if (selfSwitchWindow?.targetDark == targetDark) {
                    selfSwitchWindow = null
                }
                val err = result.exceptionOrNull()?.message ?: "unknown error"
                log("Switch to $modeLabel failed ($reason): $err")
            } else {
                if (selfSwitchWindow?.targetDark == targetDark) {
                    selfSwitchWindow = SelfSwitchWindow(targetDark, clockMs() + SELF_SWITCH_WINDOW_MS)
                }
                if (targetDark) metricSwitchToDark++ else metricSwitchToLight++
                log("$reason -> $modeLabel")
            }
        }
    }

    private fun reconcileSensor(forceRestart: Boolean = false) {
        val shouldRun = state.prefs.enabled &&
            !state.screenOff &&
            !state.yieldedToSystemSchedule &&
            !state.pausedByPowerSave
        val interval = effectiveSamplingIntervalSec(state.prefs, state.powerSaveActive)

        if (shouldRun) {
            if (!state.sensorActive || forceRestart || activeSensorIntervalSec != interval) {
                state = state.copy(sensorActive = true)
                activeSensorIntervalSec = interval
                metricSensorStarts++
                onSensorControl(true, interval)
            }
        } else if (state.sensorActive) {
            state = state.copy(sensorActive = false)
            activeSensorIntervalSec = -1
            metricSensorStops++
            onSensorControl(false, interval)
        }
    }

    private fun matchesThreshold(lux: Float, wantDark: Boolean, prefs: SenseDarkPrefs): Boolean =
        if (wantDark) lux <= prefs.downLux else lux >= prefs.upLux

    private fun canAutoSwitch(): Boolean =
        state.prefs.enabled &&
            !state.screenOff &&
            !state.pausedByManual &&
            !state.pausedByPowerSave &&
            !state.yieldedToSystemSchedule

    private fun isPausedByPowerSave(prefs: SenseDarkPrefs, powerSaveActive: Boolean): Boolean =
        prefs.enabled && powerSaveActive && prefs.powerSavePolicy == PowerSavePolicy.PAUSE

    private fun effectiveSamplingIntervalSec(prefs: SenseDarkPrefs, powerSaveActive: Boolean): Int {
        return if (powerSaveActive && prefs.powerSavePolicy == PowerSavePolicy.SLOW_SAMPLING) {
            maxOf(prefs.samplingIntervalSec, prefs.powerSaveSamplingIntervalSec)
        } else {
            prefs.samplingIntervalSec
        }
    }

    private fun cancelThrottle() {
        throttleJob?.cancel()
        throttleJob = null
    }

    private fun cancelDebounce() {
        debounceJob?.cancel()
        debounceJob = null
    }

    private fun publishState() {
        onStateChanged(state)
    }

    private fun log(message: String) {
        onLog(clockMs(), message)
    }

    companion object {
        const val SELF_SWITCH_WINDOW_MS = 2000L
    }
}
