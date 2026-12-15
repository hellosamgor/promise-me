package com.promiseme.core.domain.usecase

import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.SpiralTriggerReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EvaluateSpiralUseCaseTest {

    private val useCase = EvaluateSpiralUseCase()

    private val tiktok = MonitoredApp(
        packageName = "com.zhiliaoapp.musically",
        appLabel = "TikTok",
        maxSessionMins = 15,
        maxOpensPer20m = 4,
        isEnabled = true
    )

    private val now = 1_700_000_000_000L

    @Test
    fun `unmonitored app returns NoTrigger`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = "com.android.calculator2",
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(),
                continuousSessionMillis = 30 * 60_000L,
                recentOpenTimestampsMillis = List(10) { now - it * 1_000L },
                nowMillis = now
            )
        )
        assertEquals(SpiralEvaluationResult.NoTrigger, result)
    }

    @Test
    fun `disabled monitored app returns NoTrigger`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok.copy(isEnabled = false)),
                panicShield = PanicShield(isActive = true, expiresAt = now + 60_000L, durationMins = 30),
                continuousSessionMillis = 20 * 60_000L,
                recentOpenTimestampsMillis = emptyList(),
                nowMillis = now
            )
        )
        assertEquals(SpiralEvaluationResult.NoTrigger, result)
    }

    @Test
    fun `active panic shield triggers immediately even during snooze`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(isActive = true, expiresAt = now + 30 * 60_000L, durationMins = 30),
                continuousSessionMillis = 5_000L,
                recentOpenTimestampsMillis = listOf(now),
                snoozedUntilMillis = now + 300_000L,
                nowMillis = now
            )
        )
        assertTrue(result is SpiralEvaluationResult.Trigger)
        assertEquals(SpiralTriggerReason.PANIC_SHIELD, (result as SpiralEvaluationResult.Trigger).reason)
    }

    @Test
    fun `expired panic shield does not trigger`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(isActive = true, expiresAt = now - 1_000L, durationMins = 30),
                continuousSessionMillis = 5 * 60_000L,
                recentOpenTimestampsMillis = listOf(now),
                nowMillis = now
            )
        )
        assertEquals(SpiralEvaluationResult.NoTrigger, result)
    }

    @Test
    fun `active 5-minute snooze suppresses continuous session and rapid reopen triggers`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(),
                continuousSessionMillis = 20 * 60_000L,
                recentOpenTimestampsMillis = List(5) { now - it * 60_000L },
                snoozedUntilMillis = now + 120_000L,
                nowMillis = now
            )
        )
        assertEquals(SpiralEvaluationResult.NoTrigger, result)
    }

    @Test
    fun `continuous session reaching maxSessionMins triggers CONTINUOUS_SESSION`() {
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(),
                continuousSessionMillis = 15 * 60_000L,
                recentOpenTimestampsMillis = listOf(now - 15 * 60_000L),
                nowMillis = now
            )
        )
        assertTrue(result is SpiralEvaluationResult.Trigger)
        assertEquals(SpiralTriggerReason.CONTINUOUS_SESSION, (result as SpiralEvaluationResult.Trigger).reason)
    }

    @Test
    fun `four opens within rolling 20-minute window triggers RAPID_REOPEN`() {
        val opens = listOf(
            now - 19 * 60_000L,
            now - 12 * 60_000L,
            now - 5 * 60_000L,
            now - 10_000L
        )
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(),
                continuousSessionMillis = 10_000L,
                recentOpenTimestampsMillis = opens,
                nowMillis = now
            )
        )
        assertTrue(result is SpiralEvaluationResult.Trigger)
        assertEquals(SpiralTriggerReason.RAPID_REOPEN, (result as SpiralEvaluationResult.Trigger).reason)
    }

    @Test
    fun `opens older than 20 minutes are ignored in rolling window`() {
        val opens = listOf(
            now - 25 * 60_000L,
            now - 21 * 60_000L,
            now - 10 * 60_000L,
            now - 5 * 60_000L,
            now - 1_000L
        )
        val result = useCase(
            SpiralEvaluationInput(
                foregroundPackage = tiktok.packageName,
                monitoredApps = listOf(tiktok),
                panicShield = PanicShield(),
                continuousSessionMillis = 60_000L,
                recentOpenTimestampsMillis = opens,
                nowMillis = now
            )
        )
        assertEquals(SpiralEvaluationResult.NoTrigger, result)
    }

    @Test
    fun `snooze duration is half of configured session limit and capped at 5 minutes`() {
        assertEquals(30_000L, EvaluateSpiralUseCase.computeSnoozeDurationMillis(1))
        assertEquals(150_000L, EvaluateSpiralUseCase.computeSnoozeDurationMillis(5))
        assertEquals(300_000L, EvaluateSpiralUseCase.computeSnoozeDurationMillis(15))
        assertEquals(300_000L, EvaluateSpiralUseCase.computeSnoozeDurationMillis(30))
    }
}
