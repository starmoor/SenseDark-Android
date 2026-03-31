package com.starmoor.sensedark.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.starmoor.sensedark.R
import com.starmoor.sensedark.data.ActiveBackend
import com.starmoor.sensedark.data.PrefsRepository
import com.starmoor.sensedark.data.RuntimeState
import com.starmoor.sensedark.engine.AmbientDecisionEngine
import com.starmoor.sensedark.net.UpdateCheck
import com.starmoor.sensedark.root.PrivilegedSystemController
import com.starmoor.sensedark.root.RootSystemController
import com.starmoor.sensedark.shizuku.ShizukuController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SenseDarkService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefsRepository: PrefsRepository
    private lateinit var sensorMonitor: LightSensorMonitor
    private lateinit var engine: AmbientDecisionEngine

    private var receiverRegistered = false
    private var observerRegistered = false
    private var isForegroundActive = false

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> engine.onScreenOff()
                Intent.ACTION_USER_PRESENT -> engine.onUnlocked()
                Intent.ACTION_SCREEN_ON -> {
                    val kg = getSystemService(KeyguardManager::class.java)
                    if (kg?.isKeyguardLocked != true) {
                        engine.onUnlocked()
                    }
                }
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    engine.onSystemDarkChanged(isSystemDark(applicationContext))
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val pm = getSystemService(PowerManager::class.java)
                    engine.onPowerSaveChanged(pm?.isPowerSaveMode == true)
                }
            }
        }
    }

    private val nightModeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            val uiModeManager = getSystemService(UiModeManager::class.java)
            engine.onSystemScheduleDetected(isSystemScheduleActive(uiModeManager))
            engine.onSystemDarkChanged(isSystemDark(applicationContext))
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefsRepository = PrefsRepository(applicationContext)
        sensorMonitor = LightSensorMonitor(applicationContext)
        sensorMonitor.checkAvailability()

        engine = AmbientDecisionEngine(
            scope = serviceScope,
            clockMs = { SystemClock.elapsedRealtime() },
            onSensorControl = { running, intervalSec ->
                if (running) {
                    sensorMonitor.start(intervalSec) { lux ->
                        serviceScope.launch {
                            engine.onRawLux(lux)
                        }
                    }
                } else {
                    sensorMonitor.stop()
                }
            },
            onSwitchDarkMode = { targetDark ->
                val result = PrivilegedSystemController.setDarkMode(
                    applicationContext,
                    targetDark,
                    engine.state.prefs.privilegeBackend
                )
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message
                    RuntimeState.update { it.copy(lastError = msg) }
                } else {
                    RuntimeState.update { it.copy(lastError = null) }
                }
                result
            },
            onStateChanged = { state ->
                RuntimeState.update {
                    it.copy(
                        serviceRunning = true,
                        sensorActive = state.sensorActive,
                        liveLux = state.liveLux,
                        isDarkNow = state.isDarkNow,
                        pausedByManual = state.pausedByManual,
                        pausedByPowerSave = state.pausedByPowerSave,
                        powerSaveActive = state.powerSaveActive,
                        yieldedToSystemSchedule = state.yieldedToSystemSchedule,
                        systemScheduleActive = state.systemScheduleActive,
                        screenOff = state.screenOff,
                        pendingTargetDark = state.pendingTargetDark
                    )
                }
                SenseDarkTileService.requestRefresh(applicationContext)
            },
            onLog = { _, message ->
                RuntimeState.appendLog(System.currentTimeMillis(), message)
            }
        )

        val powerManager = getSystemService(PowerManager::class.java)
        val uiModeManager = getSystemService(UiModeManager::class.java)
        val initialScreenOff = powerManager?.isInteractive == false
        val initialPowerSave = powerManager?.isPowerSaveMode == true
        val initialDark = isSystemDark(applicationContext)
        val initialSchedule = isSystemScheduleActive(uiModeManager)

        engine.syncInitialSystemState(
            isDarkNow = initialDark,
            screenOff = initialScreenOff,
            systemScheduleActive = initialSchedule,
            powerSaveActive = initialPowerSave
        )

        registerReceivers()
        registerNightModeObserver()

        // 联网检查更新（低频随机间隔，内部吞异常，不随服务生命周期产生可观察的周期流量）
        UpdateCheck.start(serviceScope, applicationContext)

        serviceScope.launch {
            val savedPrefs = prefsRepository.prefsFlow.first()
            val backend = PrivilegedSystemController.refreshAndResolveBackend(savedPrefs.privilegeBackend)
            var bgOpt = RootSystemController.isInDozeWhitelist(applicationContext)
            if (!bgOpt && backend != ActiveBackend.NONE) {
                bgOpt = PrivilegedSystemController.optimizeBackgroundPolicy(
                    applicationContext,
                    savedPrefs.privilegeBackend
                )
            }
            RuntimeState.update {
                it.copy(
                    serviceRunning = true,
                    backgroundOptimized = bgOpt
                )
            }
            if (backend == ActiveBackend.NONE) {
                RuntimeState.appendLog(System.currentTimeMillis(), "No Shizuku or Root permission available")
            }
        }

        serviceScope.launch {
            prefsRepository.prefsFlow
                .distinctUntilChanged()
                .collect { prefs ->
                    if (!prefs.enabled) {
                        engine.stop()
                        stopSelf()
                    } else {
                        if (prefs.foregroundService && !isForegroundActive) {
                            ensureNotificationChannel()
                            startForegroundCompat(buildNotification(getString(R.string.notif_silent_running)))
                            isForegroundActive = true
                        } else if (!prefs.foregroundService && isForegroundActive) {
                            ServiceCompat.stopForeground(this@SenseDarkService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                            isForegroundActive = false
                        }
                        engine.onPrefsUpdated(prefs)
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RETAKE_CONTROL -> engine.onRetakeFromSystemSchedule()
            ACTION_RESUME_MANUAL -> engine.onManualResume()
            ACTION_REGISTER_SELF_SWITCH -> {
                val targetDark = intent.getBooleanExtra(EXTRA_TARGET_DARK, false)
                engine.registerExternalSelfSwitch(targetDark)
            }
            ACTION_STOP_AND_EXIT -> {
                serviceScope.launch {
                    prefsRepository.setEnabled(false)
                    engine.stop()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val isDark = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        engine.onSystemDarkChanged(isDark)
    }

    override fun onDestroy() {
        unregisterReceivers()
        unregisterNightModeObserver()
        engine.stop()
        sensorMonitor.release()
        ShizukuController.unbind()
        serviceScope.cancel()
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        RuntimeState.update {
            it.copy(
                serviceRunning = false,
                sensorActive = false,
                pendingTargetDark = null
            )
        }
        SenseDarkTileService.requestRefresh(applicationContext)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterReceivers() {
        if (!receiverRegistered) return
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: IllegalArgumentException) {
        }
        receiverRegistered = false
    }

    private fun registerNightModeObserver() {
        if (observerRegistered) return
        contentResolver.registerContentObserver(
            Settings.Secure.getUriFor("ui_night_mode"),
            false,
            nightModeObserver
        )
        observerRegistered = true
    }

    private fun unregisterNightModeObserver() {
        if (!observerRegistered) return
        contentResolver.unregisterContentObserver(nightModeObserver)
        observerRegistered = false
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, notification, fgsType)
    }

    private fun buildNotification(subtitle: String): Notification {
        val launchIntent = Intent(this, com.starmoor.sensedark.ui.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, SenseDarkService::class.java).apply {
            action = ACTION_STOP_AND_EXIT
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sensedark_mono)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .addAction(0, getString(R.string.notif_action_stop_exit), stopPendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "sensedark_service"
        private const val NOTIF_ID = 1001

        private const val ACTION_RETAKE_CONTROL = "com.starmoor.sensedark.action.RETAKE_CONTROL"
        private const val ACTION_RESUME_MANUAL = "com.starmoor.sensedark.action.RESUME_MANUAL"
        private const val ACTION_REGISTER_SELF_SWITCH = "com.starmoor.sensedark.action.REGISTER_SELF_SWITCH"
        private const val ACTION_STOP_AND_EXIT = "com.starmoor.sensedark.action.STOP_AND_EXIT"
        private const val EXTRA_TARGET_DARK = "target_dark"

        fun start(context: Context, foreground: Boolean = false) {
            val intent = Intent(context, SenseDarkService::class.java)
            if (foreground) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SenseDarkService::class.java))
        }

        fun retakeControl(context: Context, foreground: Boolean = false) {
            val intent = Intent(context, SenseDarkService::class.java).apply {
                action = ACTION_RETAKE_CONTROL
            }
            if (foreground) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun resumeManual(context: Context, foreground: Boolean = false) {
            val intent = Intent(context, SenseDarkService::class.java).apply {
                action = ACTION_RESUME_MANUAL
            }
            if (foreground) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun notifyTestSelfSwitch(context: Context, targetDark: Boolean) {
            if (!RuntimeState.snapshot.value.serviceRunning) return
            val intent = Intent(context, SenseDarkService::class.java).apply {
                action = ACTION_REGISTER_SELF_SWITCH
                putExtra(EXTRA_TARGET_DARK, targetDark)
            }
            context.startService(intent)
        }

        fun isSystemDark(context: Context): Boolean {
            return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        fun isSystemScheduleActive(uiModeManager: UiModeManager?): Boolean {
            val mode = uiModeManager?.nightMode ?: return false
            return mode == UiModeManager.MODE_NIGHT_AUTO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == UiModeManager.MODE_NIGHT_CUSTOM)
        }
    }
}
