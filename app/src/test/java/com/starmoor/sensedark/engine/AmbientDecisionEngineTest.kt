package com.starmoor.sensedark.engine

import com.starmoor.sensedark.data.PowerSavePolicy
import com.starmoor.sensedark.data.SenseDarkPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AmbientDecisionEngineTest {

    private class Harness(scope: TestScope, initialDark: Boolean = false) {
        val switchCalls = mutableListOf<Boolean>()
        val sensorEvents = mutableListOf<Pair<Boolean, Int>>()
        var engine: AmbientDecisionEngine

        init {
            engine = AmbientDecisionEngine(
                scope = scope.backgroundScope,
                clockMs = { scope.testScheduler.currentTime },
                onSensorControl = { running, interval ->
                    sensorEvents.add(running to interval)
                },
                onSwitchDarkMode = { targetDark ->
                    switchCalls.add(targetDark)
                    Result.success(Unit)
                }
            )
            engine.syncInitialSystemState(
                isDarkNow = initialDark,
                screenOff = false,
                systemScheduleActive = false
            )
        }
    }

    @Test
    fun switchToDarkAfterDelay() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 2, samplingIntervalSec = 3)
        )
        runCurrent()

        h.engine.onRawLux(5f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        advanceTimeBy(1900)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)
    }

    @Test
    fun switchToLightAfterDelay() = runTest {
        val h = Harness(this, initialDark = true)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 2, samplingIntervalSec = 3)
        )
        runCurrent()

        h.engine.onRawLux(30f)
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(listOf(false), h.switchCalls)
    }

    @Test
    fun hysteresisZoneNoSwitch() = runTest {
        val hLight = Harness(this, initialDark = false)
        hLight.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0)
        )
        hLight.engine.onRawLux(15f)
        advanceTimeBy(5000)
        runCurrent()
        assertTrue(hLight.switchCalls.isEmpty())

        val hDark = Harness(this, initialDark = true)
        hDark.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0)
        )
        hDark.engine.onRawLux(15f)
        advanceTimeBy(5000)
        runCurrent()
        assertTrue(hDark.switchCalls.isEmpty())
    }

    @Test
    fun briefShadowCancelsDebounce() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 2, samplingIntervalSec = 1)
        )
        runCurrent()

        h.engine.onRawLux(5f)
        advanceTimeBy(1000)
        runCurrent()
        h.engine.onRawLux(20f)

        advanceTimeBy(4000)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())
    }

    @Test
    fun briefShadowCancelsDebounceUnderDefaultInterval() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 130, downLux = 20, switchDelaySec = 2, samplingIntervalSec = 3)
        )
        runCurrent()

        // t=0: 短暂遮挡跌破深色阈值，进入 2s 防抖
        h.engine.onRawLux(5f)
        runCurrent()
        assertEquals(true, h.engine.state.pendingTargetDark)

        // t=0.5s: 遮挡移开回到滞回带（处于 3s 采样节流期内），应立即取消防抖且 2s 到点不误切
        advanceTimeBy(500)
        h.engine.onRawLux(80f)
        runCurrent()
        assertEquals(null, h.engine.state.pendingTargetDark)

        advanceTimeBy(3000)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())
    }

    @Test
    fun instantSwitchWhenDelayZero() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0)
        )
        runCurrent()

        h.engine.onRawLux(5f)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)
    }

    @Test
    fun trailingEdgeThrottlePreservesLastSample() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0, samplingIntervalSec = 3)
        )
        runCurrent()

        // t=0: 处于滞回区，消费本次采样窗口
        h.engine.onRawLux(20f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        // t=0.5s: 跌破阈值后保持静止，应由 trailing-edge 在 t=3.0s 补评估
        advanceTimeBy(500)
        h.engine.onRawLux(5f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        advanceTimeBy(2499)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)
    }

    @Test
    fun selfSwitchEchoDoesNotPause() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0, pauseOnManual = true)
        )
        runCurrent()

        h.engine.onRawLux(5f)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)

        advanceTimeBy(300)
        h.engine.onSystemDarkChanged(true)
        runCurrent()
        assertFalse(h.engine.state.pausedByManual)
        assertTrue(h.engine.state.isDarkNow)
    }

    @Test
    fun manualSwitchPausesUntilUnlock() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0, pauseOnManual = true)
        )
        runCurrent()

        h.engine.onSystemDarkChanged(true)
        assertTrue(h.engine.state.pausedByManual)

        h.engine.onRawLux(50f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        h.engine.onUnlocked()
        assertFalse(h.engine.state.pausedByManual)

        h.engine.onRawLux(50f)
        runCurrent()
        assertEquals(listOf(false), h.switchCalls)
    }

    @Test
    fun screenOffStopsSensorAndCancelsPending() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 2)
        )
        runCurrent()
        assertTrue(h.engine.state.sensorActive)

        h.engine.onRawLux(5f)
        advanceTimeBy(1000)
        runCurrent()

        h.engine.onScreenOff()
        assertFalse(h.engine.state.sensorActive)

        advanceTimeBy(3000)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())
    }

    @Test
    fun prefsSanitizationPreventsInvertedThresholds() {
        val dirty = SenseDarkPrefs(upLux = 10, downLux = 15).sanitized()
        assertEquals(10, dirty.upLux)
        assertEquals(9, dirty.downLux)
        assertTrue(dirty.downLux < dirty.upLux)

        val minEdge = SenseDarkPrefs(upLux = 1, downLux = 1).sanitized()
        assertEquals(1, minEdge.upLux)
        assertEquals(0, minEdge.downLux)
    }

    @Test
    fun systemScheduleDetectedYieldsAndStopsSensor() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 2)
        )
        runCurrent()
        assertTrue(h.engine.state.sensorActive)

        h.engine.onRawLux(5f)
        advanceTimeBy(1000)
        runCurrent()

        h.engine.onSystemScheduleDetected(true)
        assertTrue(h.engine.state.yieldedToSystemSchedule)
        assertFalse(h.engine.state.sensorActive)

        advanceTimeBy(3000)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        // 解锁时绝不自动抢回
        h.engine.onScreenOff()
        h.engine.onUnlocked()
        assertTrue(h.engine.state.yieldedToSystemSchedule)
        assertFalse(h.engine.state.sensorActive)
    }

    @Test
    fun retakeControlFromSystemScheduleResumesSensor() = runTest {
        val h = Harness(this, initialDark = true)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 25, downLux = 10, switchDelaySec = 0)
        )
        runCurrent()

        h.engine.onSystemScheduleDetected(true)
        assertTrue(h.engine.state.yieldedToSystemSchedule)
        assertFalse(h.engine.state.sensorActive)

        h.engine.onRetakeFromSystemSchedule()
        runCurrent()
        assertFalse(h.engine.state.yieldedToSystemSchedule)
        assertTrue(h.engine.state.sensorActive)
        // 同态接管命令：当前 isDarkNow=true，发送 true 退出系统定时
        assertEquals(listOf(true), h.switchCalls)
        assertFalse(h.engine.state.pausedByManual)

        // 恢复自动切换
        h.engine.onSystemDarkChanged(true)
        advanceTimeBy(3000)
        h.engine.onRawLux(40f)
        runCurrent()
        assertEquals(listOf(true, false), h.switchCalls)
    }

    @Test
    fun `power save slow sampling widens sensor interval and restores on exit`() = runTest {
        val h = Harness(this)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(
                enabled = true,
                samplingIntervalSec = 3,
                powerSavePolicy = PowerSavePolicy.SLOW_SAMPLING,
                powerSaveSamplingIntervalSec = 30
            )
        )
        runCurrent()
        assertEquals(true to 3, h.sensorEvents.last())

        h.engine.onPowerSaveChanged(true)
        runCurrent()
        assertTrue(h.engine.state.powerSaveActive)
        assertFalse(h.engine.state.pausedByPowerSave)
        assertEquals(true to 30, h.sensorEvents.last())

        h.engine.onPowerSaveChanged(false)
        runCurrent()
        assertFalse(h.engine.state.powerSaveActive)
        assertEquals(true to 3, h.sensorEvents.last())
    }

    @Test
    fun `power save pause stops sensor and resumes when power save ends`() = runTest {
        val h = Harness(this)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(
                enabled = true,
                upLux = 25,
                downLux = 10,
                switchDelaySec = 0,
                powerSavePolicy = PowerSavePolicy.PAUSE
            )
        )
        runCurrent()
        assertTrue(h.engine.state.sensorActive)

        h.engine.onPowerSaveChanged(true)
        runCurrent()
        assertTrue(h.engine.state.pausedByPowerSave)
        assertFalse(h.engine.state.sensorActive)

        h.engine.onRawLux(5f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        h.engine.onPowerSaveChanged(false)
        runCurrent()
        assertFalse(h.engine.state.pausedByPowerSave)
        assertTrue(h.engine.state.sensorActive)

        h.engine.onRawLux(5f)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)
    }

    @Test
    fun `sanitized enforces new up and down lux bounds`() {
        val clamped = SenseDarkPrefs(upLux = 450, downLux = 80).sanitized()
        assertEquals(SenseDarkPrefs.MAX_UP_LUX, clamped.upLux)
        assertEquals(SenseDarkPrefs.MAX_DOWN_LUX, clamped.downLux)

        val validHigh = SenseDarkPrefs(upLux = 250, downLux = 50).sanitized()
        assertEquals(250, validHigh.upLux)
        assertEquals(50, validHigh.downLux)
    }

    @Test
    fun `metrics track callbacks throttled screenOff switches and sensor lifecycle`() = runTest {
        val h = Harness(this, initialDark = false)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 130, downLux = 20, switchDelaySec = 0, samplingIntervalSec = 3)
        )
        runCurrent()

        h.engine.onRawLux(50f)
        advanceTimeBy(500)
        h.engine.onRawLux(10f)
        runCurrent()

        advanceTimeBy(2500)
        runCurrent()
        assertEquals(listOf(true), h.switchCalls)

        h.engine.onScreenOff()
        h.engine.onRawLux(5f)
        runCurrent()

        val m = h.engine.metricsSnapshot()
        assertEquals(3L, m.alsCallbacks)
        assertEquals(1L, m.alsThrottled)
        assertEquals(1L, m.alsWhileScreenOff)
        assertEquals(1L, m.switchToDark)
        assertEquals(0L, m.switchToLight)
        assertEquals(1L, m.sensorStarts)
        assertEquals(1L, m.sensorStops)
    }

    @Test
    fun `threshold change re-evaluates stationary liveLux immediately`() = runTest {
        val h = Harness(this, initialDark = true)
        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 200, downLux = 20, switchDelaySec = 0, samplingIntervalSec = 3)
        )
        runCurrent()

        h.engine.onRawLux(150f)
        runCurrent()
        assertTrue(h.switchCalls.isEmpty())

        h.engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 130, downLux = 20, switchDelaySec = 0, samplingIntervalSec = 3)
        )
        runCurrent()
        assertEquals(listOf(false), h.switchCalls)
    }

    @Test
    fun `slow privileged switch refreshes selfSwitchWindow to avoid false manual pause`() = runTest {
        val switchCalls = mutableListOf<Boolean>()
        val engine = AmbientDecisionEngine(
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            onSensorControl = { _, _ -> },
            onSwitchDarkMode = { targetDark ->
                kotlinx.coroutines.delay(1800)
                switchCalls.add(targetDark)
                Result.success(Unit)
            }
        )
        engine.syncInitialSystemState(isDarkNow = false, screenOff = false, systemScheduleActive = false)
        engine.onPrefsUpdated(
            SenseDarkPrefs(enabled = true, upLux = 130, downLux = 20, switchDelaySec = 0, pauseOnManual = true)
        )
        runCurrent()

        engine.onRawLux(5f)
        advanceTimeBy(1800)
        runCurrent()
        assertEquals(listOf(true), switchCalls)

        // 500ms after the slow switch finishes (2300ms total > 2000ms original window)
        advanceTimeBy(500)
        engine.onSystemDarkChanged(true)
        runCurrent()
        assertFalse(engine.state.pausedByManual)
        assertTrue(engine.state.isDarkNow)
    }
}
