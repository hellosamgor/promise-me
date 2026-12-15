package com.promiseme.core.domain.usecase

import com.promiseme.core.model.HabitType
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import java.time.ZoneId
import javax.inject.Inject

data class AwardRpRequest(
    val habitType: HabitType,
    val durationMins: Int,
    val takeawayNote: String? = null,
    val externalRecordId: String? = null,
    val isCirclePeerTagged: Boolean = false
)

sealed interface AwardRpResult {
    data class Awarded(
        val proofLog: ProofLog,
        val streakUpdate: StreakUpdateResult
    ) : AwardRpResult

    data class DailyLimitReached(
        val habitType: HabitType,
        val dailyLimit: Int
    ) : AwardRpResult

    data class ThresholdNotMet(
        val habitType: HabitType,
        val requiredMins: Int
    ) : AwardRpResult

    data object DuplicateRecord : AwardRpResult
}

/**
 * Awards Reclaimed Points (RP) for a verified real-world habit while enforcing:
 * - Minimum duration thresholds (15m for Move/Read, 30m extended bonus)
 * - Per-habit daily claim limits (1x/day for Move/Read/Hangout, 2x/day for Quick Reset)
 * - External record deduplication (for Phase 2 Health Connect records)
 * - +15 RP Off-Ramp Bonus when completed within 20 minutes of taking an Off-Ramp
 * - Automatic streak & Rest Pass progression
 */
class AwardReclaimedPointsUseCase @Inject constructor(
    private val habitRepository: HabitRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val updateStreakAndRestPassUseCase: UpdateStreakAndRestPassUseCase,
    private val timeProvider: TimeProvider
) {

    suspend operator fun invoke(request: AwardRpRequest): AwardRpResult {
        val nowMillis = timeProvider.nowMillis()

        // 1. Deduplication check for external records (Health Connect ready)
        if (!request.externalRecordId.isNullOrBlank() &&
            habitRepository.hasExternalRecord(request.externalRecordId)
        ) {
            return AwardRpResult.DuplicateRecord
        }

        // 2. Duration threshold validation for timed habits
        if ((request.habitType == HabitType.MOVE || request.habitType == HabitType.READ) &&
            request.durationMins < request.habitType.minDurationMins
        ) {
            return AwardRpResult.ThresholdNotMet(
                habitType = request.habitType,
                requiredMins = request.habitType.minDurationMins
            )
        }

        // 3. Enforce per-habit daily limit within local calendar day [00:00:00, 23:59:59.999]
        val (startOfDayMillis, endOfDayMillis) = todayBoundsMillis()
        val countToday = habitRepository.getCountForHabitToday(
            habitType = request.habitType,
            startOfDayMillis = startOfDayMillis,
            endOfDayMillis = endOfDayMillis
        )
        if (countToday >= request.habitType.dailyLimit) {
            return AwardRpResult.DailyLimitReached(
                habitType = request.habitType,
                dailyLimit = request.habitType.dailyLimit
            )
        }

        // 4. Calculate base RP (with extended duration or Circle peer tag bonuses)
        val basePoints = when (request.habitType) {
            HabitType.MOVE, HabitType.READ -> {
                if (request.durationMins >= EXTENDED_DURATION_MINS) {
                    request.habitType.extendedRp
                } else {
                    request.habitType.baseRp
                }
            }
            HabitType.QUICK_RESET -> request.habitType.baseRp
            HabitType.HANGOUT -> {
                request.habitType.baseRp + if (request.isCirclePeerTagged) CIRCLE_PEER_TAG_BONUS_RP else 0
            }
        }

        // 5. Apply +15 RP Off-Ramp bonus if active within 20-minute window
        val offRampState = userPreferencesRepository.getOffRampState()
        val applyOffRampBonus = offRampState.isActive(nowMillis)
        val totalPoints = basePoints + if (applyOffRampBonus) OffRampState.OFF_RAMP_BONUS_RP else 0

        if (applyOffRampBonus) {
            userPreferencesRepository.clearOffRampPending()
        }

        // 6. Persist ProofLog locally
        val draftLog = ProofLog(
            habitType = request.habitType,
            pointsEarned = totalPoints,
            offRampBonus = applyOffRampBonus,
            durationMins = request.durationMins,
            takeawayNote = request.takeawayNote?.trim()?.takeIf { it.isNotEmpty() },
            externalRecordId = request.externalRecordId,
            createdAt = nowMillis,
            syncedToCloud = false
        )
        val insertedId = habitRepository.insertProofLog(draftLog)
        val savedLog = draftLog.copy(id = insertedId)

        // 7. Credit Banked Minutes & Update Streak / Rest Passes
        userPreferencesRepository.addBankedMinutes(totalPoints)
        val streakUpdate = updateStreakAndRestPassUseCase.recordVerifiedHabit(pointsEarned = totalPoints)

        return AwardRpResult.Awarded(
            proofLog = savedLog,
            streakUpdate = streakUpdate
        )
    }

    private fun todayBoundsMillis(): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = timeProvider.today()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        return start to end
    }

    companion object {
        const val EXTENDED_DURATION_MINS = 30
        const val CIRCLE_PEER_TAG_BONUS_RP = 10
    }
}
