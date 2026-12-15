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
import com.promiseme.core.model.MonitorLiveStatus
import com.promiseme.core.model.MonitorRuntimeState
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

    // In-memory daily usage & rolling reopen telemetry (never leaves device)
    @Volatile private var currentForegroundPackage: String? = null
    @Volatile private var lastPollMillis: Long = 0L
    @Volatile private var currentDateKey: String = ""
    private val dailyUsedSecondsByKey = ConcurrentHashMap<String, Int>()
    private val recentOpenTimestamps = ConcurrentHashMap<String, MutableList<Long>>()
    private val snoozedUntilByPackage = ConcurrentHashMap<String, Long>()
    private val snoozeCountByPackage = ConcurrentHashMap<String, Int>()
    private var lastProcessedEventTimestamp: Long = 0L

    override fun onCreate() {
        super.onCreate()
        overlayController = SpiralOverlayController(this)
        ensureNotificationChannel()
        startForegroundSafely()
        MonitorRuntimeState.update { it.copy(isRunning = true) }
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
            MonitorRuntimeState.setStopped()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopPolling()
        overlayController.dismiss()
        MonitorRuntimeState.setStopped()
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
                lastPollMillis = 0L
                lifecycleScope.launch(Dispatchers.Main) {
                    overlayController.dismiss()
                }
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
        val todayKey = timeProvider.today().toString()
        if (currentDateKey.isNotEmpty() && currentDateKey != todayKey) {
            // New calendar day: reset daily view budgets and extension counters
            dailyUsedSecondsByKey.clear()
            snoozeCountByPackage.clear()
            snoozedUntilByPackage.clear()
            recentOpenTimestamps.clear()
        }
        currentDateKey = todayKey

        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return

        val events = runCatching {
            usageStatsManager.queryEvents(now - QUERY_LOOKBACK_MILLIS, now)
        }.getOrNull() ?: return

        val monitoredApps = monitorRepository.getMonitoredApps()
        val monitoredPackageSet = monitoredApps.filter { it.isEnabled }.map { it.packageName }.toSet()
        val isSharedPool = userPreferencesRepository.getSharedLimitEnabled()

        val event = UsageEvents.Event()
        val cutoff = now - EvaluateSpiralUseCase.ROLLING_WINDOW_MILLIS
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp <= lastProcessedEventTimestamp) continue
            lastProcessedEventTimestamp = event.timeStamp

            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                val pkg = event.packageName ?: continue
                if (pkg != currentForegroundPackage) {
                    val isNowMonitored = pkg in monitoredPackageSet
                    currentForegroundPackage = pkg

                    if (isNowMonitored) {
                        val sharedHistory = recentOpenTimestamps.getOrPut(SHARED_POOL_KEY) { mutableListOf() }
                        val lastSharedOpen = sharedHistory.lastOrNull() ?: 0L
                        if (event.timeStamp - lastSharedOpen >= MIN_REOPEN_GAP_MILLIS) {
                            sharedHistory.add(event.timeStamp)
                        }
                        sharedHistory.removeAll { it < cutoff }
                    }

                    val history = recentOpenTimestamps.getOrPut(pkg) { mutableListOf() }
                    val lastPkgOpen = history.lastOrNull() ?: 0L
                    if (event.timeStamp - lastPkgOpen >= MIN_REOPEN_GAP_MILLIS) {
                        history.add(event.timeStamp)
                    }
                    history.removeAll { it < cutoff }
                }
            }
        }

        val activePackage = currentForegroundPackage
        val defaultLimitSec = (monitoredApps.firstOrNull { it.isEnabled }?.maxSessionMins ?: 15) * 60
        val activeTrackedApp = monitoredApps.firstOrNull { it.isEnabled && it.packageName == activePackage }
        val trackingKey = if (isSharedPool) SHARED_POOL_KEY else (activeTrackedApp?.packageName ?: SHARED_POOL_KEY)

        // Hydrate today's persisted daily usage for this trackingKey if not yet cached in memory
        val priorUsedSec = dailyUsedSecondsByKey[trackingKey]
            ?: userPreferencesRepository.getDailyUsedViewSeconds(todayKey, trackingKey).also {
                dailyUsedSecondsByKey[trackingKey] = it
            }

        val snoozeUntil = snoozedUntilByPackage[trackingKey]
        val isCurrentlySnoozed = snoozeUntil != null && now < snoozeUntil
        val deltaSec = if (lastPollMillis > 0L) {
            ((now - lastPollMillis) / 1_000L).toInt().coerceIn(1, 10)
        } else {
            (POLL_INTERVAL_MILLIS / 1_000L).toInt()
        }
        lastPollMillis = now

        val updatedUsedSec = if (activeTrackedApp != null && !isCurrentlySnoozed) {
            val next = priorUsedSec + deltaSec
            dailyUsedSecondsByKey[trackingKey] = next
            userPreferencesRepository.setDailyUsedViewSeconds(todayKey, trackingKey, next)
            next
        } else {
            priorUsedSec
        }

        val effectiveLimitSec = (activeTrackedApp?.maxSessionMins ?: (defaultLimitSec / 60)) * 60
        val remainingViewSec = (effectiveLimitSec - updatedUsedSec).coerceAtLeast(0)
        val snoozeRemSec = snoozeUntil
            ?.let { ((it - now) / 1_000L).toInt() }
            ?.takeIf { it > 0 }

        MonitorRuntimeState.update {
            MonitorLiveStatus(
                isRunning = true,
                isSharedPool = isSharedPool,
                activeAppLabel = activeTrackedApp?.appLabel,
                remainingViewSeconds = remainingViewSec,
                limitSeconds = effectiveLimitSec,
                snoozeRemainingSeconds = snoozeRemSec
            )
        }

        if (activePackage == null) return
        // Never interrupt Promise-Me itself or critical Android system/settings packages
        if (activePackage == packageName || activePackage in PROTECTED_SYSTEM_PACKAGES) return

        val panicShield = monitorRepository.getPanicShield()
        val evaluation = evaluateSpiralUseCase(
            SpiralEvaluationInput(
                foregroundPackage = activePackage,
                monitoredApps = monitoredApps,
                panicShield = panicShield,
                continuousSessionMillis = updatedUsedSec * 1_000L,
                recentOpenTimestampsMillis = emptyList(),
                snoozedUntilMillis = snoozeUntil,
                nowMillis = now
            )
        )

        if (evaluation is SpiralEvaluationResult.Trigger) {
            val pact = pactRepository.getPersonalPact()
            val noteText = pact?.noteText?.takeIf { it.isNotBlank() }
                ?: "Take a breath. Put the phone down for 15 minutes and do something that makes you feel good."
            val isDark = userPreferencesRepository.isDarkModeEnabled.first() ?: false
            val bankedMinutes = userPreferencesRepository.getBankedMinutes()
            val snoozeDurationMillis = EvaluateSpiralUseCase.computeSnoozeDurationMillis(evaluation.app.maxSessionMins)
            val usedSnoozes = snoozeCountByPackage[trackingKey] ?: 0
            val snoozesRemaining = (EvaluateSpiralUseCase.MAX_SNOOZES_PER_SESSION - usedSnoozes).coerceAtLeast(0)

            withContext(Dispatchers.Main) {
                overlayController.show(
                    appLabel = evaluation.app.appLabel,
                    noteToFutureMe = noteText,
                    reason = evaluation.reason,
                    snoozeDurationMillis = snoozeDurationMillis,
                    snoozesRemaining = snoozesRemaining,
                    bankedMinutes = bankedMinutes,
                    isDarkMode = isDark,
                    onTakeOffRamp = {
                        handleTakeOffRamp(evaluation.app.packageName, trackingKey, evaluation.reason)
                    },
                    onSpendBankedMinutes = { minutesToSpend ->
                        handleSpendBankedMinutes(
                            targetPackage = evaluation.app.packageName,
                            trackingKey = trackingKey,
                            reason = evaluation.reason,
                            minutesToSpend = minutesToSpend
                        )
                    },
                    onSnooze = {
                        handleSnooze(
                            targetPackage = evaluation.app.packageName,
                            trackingKey = trackingKey,
                            reason = evaluation.reason,
                            snoozeDurationMillis = snoozeDurationMillis
                        )
                    },
                    onCloseApp = {
                        handleCloseApp(
                            targetPackage = evaluation.app.packageName,
                            trackingKey = trackingKey,
                            reason = evaluation.reason
                        )
                    }
                )
            }
        }
    }

    private fun handleTakeOffRamp(
        targetPackage: String,
        trackingKey: String,
        reason: SpiralTriggerReason
    ) {
        val now = timeProvider.nowMillis()
        recentOpenTimestamps.remove(trackingKey)
        recentOpenTimestamps.remove(SHARED_POOL_KEY)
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

    private fun handleSpendBankedMinutes(
        targetPackage: String,
        trackingKey: String,
        reason: SpiralTriggerReason,
        minutesToSpend: Int
    ) {
        val now = timeProvider.nowMillis()
        snoozedUntilByPackage[trackingKey] = now + (minutesToSpend.coerceAtLeast(1) * 60_000L)
        lifecycleScope.launch(Dispatchers.IO) {
            userPreferencesRepository.spendBankedMinutes(minutesToSpend)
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

    private fun handleSnooze(
        targetPackage: String,
        trackingKey: String,
        reason: SpiralTriggerReason,
        snoozeDurationMillis: Long
    ) {
        val now = timeProvider.nowMillis()
        snoozeCountByPackage[trackingKey] = (snoozeCountByPackage[trackingKey] ?: 0) + 1
        snoozedUntilByPackage[trackingKey] = now + snoozeDurationMillis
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

    private fun handleCloseApp(
        targetPackage: String,
        trackingKey: String,
        reason: SpiralTriggerReason
    ) {
        val now = timeProvider.nowMillis()
        currentForegroundPackage = null
        recentOpenTimestamps.remove(trackingKey)
        recentOpenTimestamps.remove(SHARED_POOL_KEY)
        lifecycleScope.launch(Dispatchers.IO) {
            monitorRepository.logSpiralEvent(
                SpiralEvent(
                    packageName = targetPackage,
                    triggeredAt = now,
                    triggerReason = reason,
                    actionTaken = SpiralAction.DISMISSED
                )
            )
        }
        navigateToHomeScreen()
    }

    private fun navigateToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(homeIntent) }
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
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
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

        val stopIntent = Intent(this, SpiralMonitorService::class.java).apply {
            action = ACTION_STOP_MONITOR
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Promise-Me Pact Guard Active")
            .setContentText("100% on-device • Pauses automatically when screen is off")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop Guard",
                stopPendingIntent
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "promise_me_monitor_channel"
        const val NOTIFICATION_ID = 1001
        const val POLL_INTERVAL_MILLIS = 5_000L
        const val QUERY_LOOKBACK_MILLIS = 60_000L
        const val MIN_REOPEN_GAP_MILLIS = 10_000L // Ignore splash/SystemUI double-resume within 10s
        const val ACTION_STOP_MONITOR = "com.promiseme.action.STOP_MONITOR"
        const val EXTRA_OPEN_OFF_RAMP = "com.promiseme.extra.OPEN_OFF_RAMP"
        private const val SHARED_POOL_KEY = "__SHARED_WATCHED_POOL__"

        private val PROTECTED_SYSTEM_PACKAGES = setOf(
            "com.android.settings",
            "com.android.systemui",
            "com.android.phone",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )

        fun start(context: Context) {
            val intent = Intent(context, SpiralMonitorService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpiralMonitorService::class.java).apply {
                action = ACTION_STOP_MONITOR
            }
            runCatching { context.startService(intent) }
        }
    }
}
