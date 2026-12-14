package com.promiseme.core.domain.usecase

import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class StreakUpdateResult(
    val streakState: StreakState,
    val streakIncremented: Boolean = false,
    val restPassEarned: Boolean = false,
    val restPassesConsumed: Int = 0,
    val streakReset: Boolean = false,
    val empathyMessage: String? = null
)

/**
 * Local Streak & Rest Pass state machine.
 *
 * Rules:
 * - Verifying any single habit on a calendar day increments the streak by +1 (once per day).
 * - Every 5 consecutive days banks 1 Rest Pass (capped at 2).
 * - If a calendar day ends with zero verified habits:
 *   - If restPassesBanked > 0, consume 1 pass per missed day and keep the streak intact.
 *   - If restPassesBanked == 0, reset currentStreak to 0 without punitive copy.
 */
class UpdateStreakAndRestPassUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider
) {

    /**
     * Evaluates whether any full calendar days were missed since [StreakState.lastVerifiedDate].
     * Safe to invoke on app launch, dashboard resume, or before recording a new habit.
     */
    suspend fun evaluateDayRollover(): StreakUpdateResult {
        val current = userPreferencesRepository.getStreakState()
        val lastDateStr = current.lastVerifiedDate ?: return StreakUpdateResult(current)
        if (current.currentStreak <= 0) return StreakUpdateResult(current)

        val lastDate = runCatching { LocalDate.parse(lastDateStr) }.getOrNull()
            ?: return StreakUpdateResult(current)
        val today = timeProvider.today()
        val daysElapsed = ChronoUnit.DAYS.between(lastDate, today)

        // Verified today (0) or yesterday (1) -> streak is healthy
        if (daysElapsed <= 1L) {
            return StreakUpdateResult(current)
        }

        val missedDays = (daysElapsed - 1L).toInt()
        var remainingPasses = current.restPassesBanked
        var consumedPasses = 0
        var streakBroken = false

        for (dayIndex in 0 until missedDays) {
            if (remainingPasses > 0) {
                remainingPasses -= 1
                consumedPasses += 1
            } else {
                streakBroken = true
                break
            }
        }

        return if (streakBroken) {
            val updated = current.copy(
                currentStreak = 0,
                restPassesBanked = remainingPasses,
                lastVerifiedDate = null
            )
            userPreferencesRepository.updateStreakState(updated)
            StreakUpdateResult(
                streakState = updated,
                restPassesConsumed = consumedPasses,
                streakReset = true,
                empathyMessage = "Fresh start today. One small habit gets your momentum rolling again."
            )
        } else {
            // Advance lastVerifiedDate to yesterday so consumed passes are not double-charged
            val updated = current.copy(
                restPassesBanked = remainingPasses,
                lastVerifiedDate = today.minusDays(1).toString()
            )
            userPreferencesRepository.updateStreakState(updated)
            StreakUpdateResult(
                streakState = updated,
                restPassesConsumed = consumedPasses,
                empathyMessage = "Life happened! Your banked Rest Pass kept your streak safe."
            )
        }
    }

    /**
     * Records a verified habit completion for today, incrementing streak once per calendar day
     * and banking a Rest Pass on every 5th consecutive day (up to 2).
     */
    suspend fun recordVerifiedHabit(pointsEarned: Int): StreakUpdateResult {
        val rollover = evaluateDayRollover()
        val current = rollover.streakState
        val todayStr = timeProvider.today().toString()

        if (current.lastVerifiedDate == todayStr) {
            // Already satisfied today's daily pact; add RP without double-incrementing streak
            val updated = current.copy(
                totalReclaimedPoints = current.totalReclaimedPoints + pointsEarned
            )
            userPreferencesRepository.updateStreakState(updated)
            return StreakUpdateResult(
                streakState = updated,
                streakIncremented = false,
                restPassesConsumed = rollover.restPassesConsumed,
                empathyMessage = rollover.empathyMessage
            )
        }

        val newStreak = current.currentStreak + 1
        val earnedPass = newStreak > 0 &&
            newStreak % StreakState.DAYS_PER_REST_PASS == 0 &&
            current.restPassesBanked < StreakState.MAX_REST_PASSES
        val newPasses = if (earnedPass) {
            (current.restPassesBanked + 1).coerceAtMost(StreakState.MAX_REST_PASSES)
        } else {
            current.restPassesBanked
        }

        val updated = current.copy(
            currentStreak = newStreak,
            restPassesBanked = newPasses,
            lastVerifiedDate = todayStr,
            totalReclaimedPoints = current.totalReclaimedPoints + pointsEarned
        )
        userPreferencesRepository.updateStreakState(updated)

        return StreakUpdateResult(
            streakState = updated,
            streakIncremented = true,
            restPassEarned = earnedPass,
            restPassesConsumed = rollover.restPassesConsumed,
            empathyMessage = if (earnedPass) {
                "5-day milestone! You banked a Rest Pass for busy days."
            } else {
                rollover.empathyMessage
            }
        )
    }
}
