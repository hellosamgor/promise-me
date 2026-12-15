package com.promiseme.core.domain.usecase

import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.SpiralTriggerReason
import javax.inject.Inject

/**
 * Snapshot of foreground usage telemetry evaluated by [EvaluateSpiralUseCase].
 */
data class SpiralEvaluationInput(
    val foregroundPackage: String,
    val monitoredApps: List<MonitoredApp>,
    val panicShield: PanicShield,
    val continuousSessionMillis: Long,
    val recentOpenTimestampsMillis: List<Long>,
    val snoozedUntilMillis: Long? = null,
    val nowMillis: Long
)

sealed interface SpiralEvaluationResult {
    data object NoTrigger : SpiralEvaluationResult
    data class Trigger(
        val app: MonitoredApp,
        val reason: SpiralTriggerReason
    ) : SpiralEvaluationResult
}

/**
 * Pure domain evaluator for detecting doomscrolling spirals.
 *
 * Trigger priority:
 * 1. Panic Shield active on a monitored app -> [SpiralTriggerReason.PANIC_SHIELD]
 * 2. Active 5-minute snooze -> suppress normal triggers
 * 3. Continuous foreground duration >= [MonitoredApp.maxSessionMins] -> [SpiralTriggerReason.CONTINUOUS_SESSION]
 * 4. Rolling 20-minute app resumes >= [MonitoredApp.maxOpensPer20m] -> [SpiralTriggerReason.RAPID_REOPEN]
 */
class EvaluateSpiralUseCase @Inject constructor() {

    operator fun invoke(input: SpiralEvaluationInput): SpiralEvaluationResult {
        val targetApp = input.monitoredApps.firstOrNull {
            it.isEnabled && it.packageName == input.foregroundPackage
        } ?: return SpiralEvaluationResult.NoTrigger

        // 1. Panic Shield overrides normal thresholds and snoozes
        if (input.panicShield.isCurrentlyActive(input.nowMillis)) {
            return SpiralEvaluationResult.Trigger(
                app = targetApp,
                reason = SpiralTriggerReason.PANIC_SHIELD
            )
        }

        // 2. Respect active 5-minute snooze window
        val snoozedUntil = input.snoozedUntilMillis
        if (snoozedUntil != null && input.nowMillis < snoozedUntil) {
            return SpiralEvaluationResult.NoTrigger
        }

        // 3. Continuous session duration check
        val maxSessionMillis = targetApp.maxSessionMins * 60_000L
        if (maxSessionMillis > 0L && input.continuousSessionMillis >= maxSessionMillis) {
            return SpiralEvaluationResult.Trigger(
                app = targetApp,
                reason = SpiralTriggerReason.CONTINUOUS_SESSION
            )
        }

        // 4. Rolling 20-minute rapid reopen count check
        val windowStart = input.nowMillis - ROLLING_WINDOW_MILLIS
        val opensInWindow = input.recentOpenTimestampsMillis.count { timestamp ->
            timestamp in windowStart..input.nowMillis
        }
        if (targetApp.maxOpensPer20m > 0 && opensInWindow >= targetApp.maxOpensPer20m) {
            return SpiralEvaluationResult.Trigger(
                app = targetApp,
                reason = SpiralTriggerReason.RAPID_REOPEN
            )
        }

        return SpiralEvaluationResult.NoTrigger
    }

    companion object {
        const val ROLLING_WINDOW_MILLIS = 20L * 60L * 1000L // 20 minutes
        const val SNOOZE_DURATION_MILLIS = 5L * 60L * 1000L // Default max cap: 5 minutes (300 seconds)
        const val MAX_SNOOZES_PER_SESSION = 3

        /**
         * Snooze extension is half of the user's configured session limit (e.g. 1m -> 30s,
         * 5m -> 2m 30s), capped at [SNOOZE_DURATION_MILLIS] (5m) and at least 15 seconds.
         */
        fun computeSnoozeDurationMillis(maxSessionMins: Int): Long {
            val halfSessionMillis = (maxSessionMins.coerceAtLeast(1) * 60_000L) / 2L
            return halfSessionMillis.coerceIn(15_000L, SNOOZE_DURATION_MILLIS)
        }
    }
}
