package com.promiseme.core.domain.usecase

import com.promiseme.core.model.HabitType
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.SpiralAction
import com.promiseme.core.model.SpiralEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class DailyRpStat(
    val date: LocalDate,
    val dayShortLabel: String,
    val totalRp: Int,
    val reclaimedMins: Int,
    val habitCount: Int
)

data class WeeklyStatsSummary(
    val dailyStats: List<DailyRpStat>,
    val weeklyTotalRp: Int,
    val weeklyReclaimedMins: Int,
    val habitCounts: Map<HabitType, Int>,
    val spiralsInterceptedCount: Int,
    val offRampsTakenCount: Int
)

/**
 * Pure domain aggregator computing 7-day Reclaimed Time analytics from local Room proof logs
 * and spiral events.
 */
class ComputeWeeklyStatsUseCase @Inject constructor() {

    operator fun invoke(
        proofLogs: List<ProofLog>,
        spiralEvents: List<SpiralEvent>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyStatsSummary {
        val windowStartDate = today.minusDays(WINDOW_DAYS - 1L)
        val days = (0 until WINDOW_DAYS).map { offset -> windowStartDate.plusDays(offset.toLong()) }

        val logsInWindow = proofLogs.filter { log ->
            val date = Instant.ofEpochMilli(log.createdAt).atZone(zoneId).toLocalDate()
            !date.isBefore(windowStartDate) && !date.isAfter(today)
        }

        val logsByDate = logsInWindow.groupBy { log ->
            Instant.ofEpochMilli(log.createdAt).atZone(zoneId).toLocalDate()
        }

        val dailyStats = days.map { date ->
            val dayLogs = logsByDate[date].orEmpty()
            DailyRpStat(
                date = date,
                dayShortLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                totalRp = dayLogs.sumOf { it.pointsEarned },
                reclaimedMins = dayLogs.sumOf { it.durationMins },
                habitCount = dayLogs.size
            )
        }

        val eventsInWindow = spiralEvents.filter { event ->
            val date = Instant.ofEpochMilli(event.triggeredAt).atZone(zoneId).toLocalDate()
            !date.isBefore(windowStartDate) && !date.isAfter(today)
        }

        val habitCounts = HabitType.entries.associateWith { type ->
            logsInWindow.count { it.habitType == type }
        }

        return WeeklyStatsSummary(
            dailyStats = dailyStats,
            weeklyTotalRp = logsInWindow.sumOf { it.pointsEarned },
            weeklyReclaimedMins = logsInWindow.sumOf { it.durationMins },
            habitCounts = habitCounts,
            spiralsInterceptedCount = eventsInWindow.size,
            offRampsTakenCount = eventsInWindow.count { it.actionTaken == SpiralAction.OFF_RAMP }
        )
    }

    companion object {
        const val WINDOW_DAYS = 7
    }
}
