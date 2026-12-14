package com.promiseme.feature.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.promiseme.core.domain.usecase.EvaluateSpiralUseCase
import com.promiseme.core.domain.usecase.SpiralEvaluationInput
import com.promiseme.core.domain.usecase.SpiralEvaluationResult
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.SpiralAction
import com.promiseme.core.model.SpiralEvent
import com.promiseme.core.model.SpiralTriggerReason
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.PactRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Screen-gated Foreground Service (foregroundServiceType="specialUse") that detects
 * doomscrolling spirals via UsageStatsManager without AccessibilityService.
 *
 * Battery optimization contract:
 * - Registers [ScreenStateReceiver] for ACTION_SCREEN_ON / ACTION_SCREEN_OFF.
 * - Polls UsageStatsManager every 5 seconds ONLY while the display is ON.
 * - Cancels the polling coroutine completely when the screen turns OFF.
 */
@AndroidEntryPoint
class SpiralMonitorService : LifecycleService() {

    @Inject lateinit var monitorRepository: MonitorRepository
    @Inject lateinit var pactRepository: PactRepository
    @Inject lateinit var userPreferencesRepository: UserPreferencesRepository
    @Inject lateinit var evaluateSpiralUseCase: EvaluateSpiralUseCase
    @Inject lateinit var timeProvider: TimeProvider

    private lateinit var overlayController: SpiralOverlayController
    private var screenStateReceiver: ScreenStateReceiver? = null
    private var pollingJob: Job? = null

    // In-memory session & rolling reopen telemetry (never leaves device)
    private var currentForegroundPackage: String? = null
    private var currentSessionStartMillis: Long = 0L
    private val recentOpenTimestamps = ConcurrentHashMap<String, MutableList<Long>>()
    private val snoozedUntilByPackage = ConcurrentHashMap<String, Long>()
    private var lastProcessedEventTimestamp: Long = 0L

    override fun onCreate() {
        super.onCreate()
        overlayController = SpiralOverlayController(this)
        ensureNotificationChannel()
        startForegroundSafely()
        registerScreenReceiver()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (powerManager.isInteractive) {
            startPolling()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP_MONITOR) {
            stopPolling()
            overlayController.dismiss()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopPolling()
        overlayController.dismiss()
        screenStateReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        screenStateReceiver = null
        super.onDestroy()
    }

    private fun registerScreenReceiver() {
        val receiver = ScreenStateReceiver(
            onScreenOn = { startPolling() },
            onScreenOff = {
                stopPolling()
                currentForegroundPackage = null
                currentSessionStartMillis = 0L
            }
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenStateReceiver = receiver
    }

    private fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = lifecycleScope.launch(Dispatchers.Default) {
            while (isActive) {
                pollUsageAndEvaluate()
                delay(POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private suspend fun pollUsageAndEvaluate() {
        if (overlayController.isShowing) return

        val now = timeProvider.nowMillis()
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return

        val events = runCatching {
            usageStatsManager.queryEvents(now - QUERY_LOOKBACK_MILLIS, now)
        }.getOrNull() ?: return

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp <= lastProcessedEventTimestamp) continue
            lastProcessedEventTimestamp = event.timeStamp

            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                val pkg = event.packageName ?: continue
                if (pkg != currentForegroundPackage) {
                    currentForegroundPackage = pkg
                    currentSessionStartMillis = event.timeStamp
                    val history = recentOpenTimestamps.getOrPut(pkg) { mutableListOf() }
                    history.add(event.timeStamp)
                    // Prune events older than rolling 20-minute window
                    val cutoff = now - EvaluateSpiralUseCase.ROLLING_WINDOW_MILLIS
                    history.removeAll { it < cutoff }
                }
            }
        }

        val activePackage = currentForegroundPackage ?: return
        // Never interrupt Promise-Me itself
        if (activePackage == packageName) return

        val monitoredApps = monitorRepository.getMonitoredApps()
        val panicShield = monitorRepository.getPanicShield()
        val continuousDuration = if (currentSessionStartMillis > 0L) {
            (now - currentSessionStartMillis).coerceAtLeast(0L)
        } else {
            0L
        }

        val evaluation = evaluateSpiralUseCase(
            SpiralEvaluationInput(
                foregroundPackage = activePackage,
                monitoredApps = monitoredApps,
                panicShield = panicShield,
                continuousSessionMillis = continuousDuration,
                recentOpenTimestampsMillis = recentOpenTimestamps[activePackage]?.toList().orEmpty(),
                snoozedUntilMillis = snoozedUntilByPackage[activePackage],
                nowMillis = now
            )
        )

        if (evaluation is SpiralEvaluationResult.Trigger) {
            val pact = pactRepository.getPersonalPact()
            val noteText = pact?.noteText?.takeIf { it.isNotBlank() }
                ?: "Take a breath. Put the phone down for 15 minutes and do something that makes you feel good."
            val isDark = userPreferencesRepository.isDarkModeEnabled.first() ?: false

            withContext(Dispatchers.Main) {
                overlayController.show(
                    appLabel = evaluation.app.appLabel,
                    noteToFutureMe = noteText,
                    reason = evaluation.reason,
                    isDarkMode = isDark,
                    onTakeOffRamp = {
                        handleTakeOffRamp(evaluation.app.packageName, evaluation.reason)
                    },
                    onSnoozeFiveMinutes = {
                        handleSnooze(evaluation.app.packageName, evaluation.reason)
                    }
                )
            }
        }
    }

    private fun handleTakeOffRamp(targetPackage: String, reason: SpiralTriggerReason) {
        val now = timeProvider.nowMillis()
        currentSessionStartMillis = 0L
        lifecycleScope.launch(Dispatchers.IO) {
            monitorRepository.logSpiralEvent(
                SpiralEvent(
                    packageName = targetPackage,
                    triggeredAt = now,
                    triggerReason = reason,
                    actionTaken = SpiralAction.OFF_RAMP
                )
            )
            userPreferencesRepository.setOffRampPending(now + OffRampState.OFF_RAMP_WINDOW_MILLIS)
        }
        launchAppForOffRamp()
    }

    private fun handleSnooze(targetPackage: String, reason: SpiralTriggerReason) {
        val now = timeProvider.nowMillis()
        snoozedUntilByPackage[targetPackage] = now + EvaluateSpiralUseCase.SNOOZE_DURATION_MILLIS
        currentSessionStartMillis = now
        lifecycleScope.launch(Dispatchers.IO) {
            monitorRepository.logSpiralEvent(
                SpiralEvent(
                    packageName = targetPackage,
                    triggeredAt = now,
                    triggerReason = reason,
                    actionTaken = SpiralAction.SNOOZE_5M
                )
            )
        }
    }

    private fun launchAppForOffRamp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_OFF_RAMP, true)
        } ?: return
        startActivity(launchIntent)
    }

    private fun startForegroundSafely() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Promise-Me Pact Guard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps your local self-pact check-in ready while your screen is on."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            null
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Promise-Me Pact Guard Active")
            .setContentText("100% on-device • Pauses automatically when screen is off")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "promise_me_monitor_channel"
        const val NOTIFICATION_ID = 1001
        const val POLL_INTERVAL_MILLIS = 5_000L
        const val QUERY_LOOKBACK_MILLIS = 60_000L
        const val ACTION_STOP_MONITOR = "com.promiseme.action.STOP_MONITOR"
        const val EXTRA_OPEN_OFF_RAMP = "com.promiseme.extra.OPEN_OFF_RAMP"

        fun start(context: Context) {
            val intent = Intent(context, SpiralMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpiralMonitorService::class.java).apply {
                action = ACTION_STOP_MONITOR
            }
            context.startService(intent)
        }
    }
}
