package com.starmoor.sensedark.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import com.starmoor.sensedark.data.RuntimeState

class LightSensorMonitor(context: Context) {

    private val sensorManager: SensorManager? =
        context.getSystemService(SensorManager::class.java)
    private val lightSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private var handlerThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var running = false
    private var currentIntervalSec = -1
    private var currentCallback: ((Float) -> Unit)? = null

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val lux = event?.values?.firstOrNull() ?: return
            currentCallback?.invoke(lux)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun checkAvailability(): Boolean {
        val available = lightSensor != null
        RuntimeState.update { it.copy(sensorAvailable = available) }
        return available
    }

    @Synchronized
    fun start(intervalSec: Int, onLux: (Float) -> Unit) {
        val sensor = lightSensor
        val manager = sensorManager
        if (sensor == null || manager == null) {
            RuntimeState.update { it.copy(sensorAvailable = false, sensorActive = false) }
            return
        }

        if (running && currentIntervalSec == intervalSec) {
            currentCallback = onLux
            return
        }

        if (running) {
            manager.unregisterListener(listener)
            running = false
        }

        if (handlerThread == null) {
            handlerThread = HandlerThread("SenseDarkSensor").apply { start() }
            sensorHandler = Handler(handlerThread!!.looper)
        }

        currentCallback = onLux
        currentIntervalSec = intervalSec
        val periodUs = intervalSec.coerceIn(1, 15) * 1_000_000
        val registered = manager.registerListener(listener, sensor, periodUs, 0, sensorHandler)
        running = registered
        RuntimeState.update {
            it.copy(
                sensorAvailable = true,
                sensorActive = registered
            )
        }
    }

    @Synchronized
    fun stop() {
        if (running) {
            sensorManager?.unregisterListener(listener)
            running = false
            currentIntervalSec = -1
        }
        RuntimeState.update { it.copy(sensorActive = false) }
    }

    @Synchronized
    fun release() {
        stop()
        currentCallback = null
        handlerThread?.quitSafely()
        handlerThread = null
        sensorHandler = null
    }
}
