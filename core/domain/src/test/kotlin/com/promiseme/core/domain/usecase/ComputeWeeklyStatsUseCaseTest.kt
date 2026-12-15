package com.promiseme.core.domain.usecase

import com.promiseme.core.model.HabitType
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.SpiralAction
import com.promiseme.core.model.SpiralEvent
import com.promiseme.core.model.SpiralTriggerReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ComputeWeeklyStatsUseCaseTest {

    private val useCase = ComputeWeeklyStatsUseCase()
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 14)

    @Test
    fun `aggregates exact 7-day window and excludes older entries`() {
        val eightDaysAgo = today.minusDays(8).atTime(12, 0).toInstant(zone).toEpochMilli()
        val twoDaysAgo = today.minusDays(2).atTime(10, 0).toInstant(zone).toEpochMilli()
        val todayMillis = today.atTime(15, 0).toInstant(zone).toEpochMilli()

        val logs = listOf(
            ProofLog(
                id = 1,
                habitType = HabitType.READ,
                pointsEarned = 30,
                offRampBonus = false,
                durationMins = 15,
                createdAt = eightDaysAgo // outside 7-day window
            ),
            ProofLog(
                id = 2,
                habitType = HabitType.MOVE,
                pointsEarned = 45,
                offRampBonus = true,
                durationMins = 20,
                createdAt = twoDaysAgo
            ),
            ProofLog(
                id = 3,
                habitType = HabitType.QUICK_RESET,
                pointsEarned = 15,
                offRampBonus = false,
                durationMins = 2,
                createdAt = todayMillis
            )
        )

        val events = listOf(
            SpiralEvent(
                packageName = "com.google.android.youtube",
                triggeredAt = eightDaysAgo, // outside
                triggerReason = SpiralTriggerReason.CONTINUOUS_SESSION,
                actionTaken = SpiralAction.OFF_RAMP
            ),
            SpiralEvent(
                packageName = "com.google.android.youtube",
                triggeredAt = twoDaysAgo,
                triggerReason = SpiralTriggerReason.RAPID_REOPEN,
                actionTaken = SpiralAction.OFF_RAMP
            ),
            SpiralEvent(
                packageName = "com.instagram.android",
                triggeredAt = todayMillis,
                triggerReason = SpiralTriggerReason.PANIC_SHIELD,
                actionTaken = SpiralAction.DISMISSED
            )
        )

        val summary = useCase(logs, events, today = today, zoneId = zone)

        assertEquals(7, summary.dailyStats.size)
        assertEquals(today.minusDays(6), summary.dailyStats.first().date)
        assertEquals(today, summary.dailyStats.last().date)
        assertEquals(60, summary.weeklyTotalRp)
        assertEquals(22, summary.weeklyReclaimedMins)
        assertEquals(1, summary.habitCounts[HabitType.MOVE])
        assertEquals(1, summary.habitCounts[HabitType.QUICK_RESET])
        assertEquals(0, summary.habitCounts[HabitType.READ])
        assertEquals(2, summary.spiralsInterceptedCount)
        assertEquals(1, summary.offRampsTakenCount)
    }

    @Test
    fun `returns zeroed 7-day buckets when no habits logged`() {
        val summary = useCase(emptyList(), emptyList(), today = today, zoneId = zone)

        assertEquals(7, summary.dailyStats.size)
        assertEquals(0, summary.weeklyTotalRp)
        assertEquals(0, summary.weeklyReclaimedMins)
        assertEquals(0, summary.offRampsTakenCount)
    }
}
