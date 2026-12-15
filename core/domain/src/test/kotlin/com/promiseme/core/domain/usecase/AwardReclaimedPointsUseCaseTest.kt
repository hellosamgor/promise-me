package com.promiseme.core.domain.usecase

import com.promiseme.core.model.HabitType
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate

class AwardReclaimedPointsUseCaseTest {

    private lateinit var habitRepository: HabitRepository
    private lateinit var userPreferencesRepository: UserPreferencesRepository
    private lateinit var timeProvider: TimeProvider
    private lateinit var updateStreakUseCase: UpdateStreakAndRestPassUseCase
    private lateinit var awardUseCase: AwardReclaimedPointsUseCase

    private val nowMillis = 1_795_000_000_000L
    private val today = LocalDate.of(2026, 11, 20)

    @BeforeEach
    fun setup() {
        habitRepository = mockk(relaxed = true)
        userPreferencesRepository = mockk(relaxed = true)
        timeProvider = mockk()

        every { timeProvider.nowMillis() } returns nowMillis
        every { timeProvider.today() } returns today

        coEvery { habitRepository.hasExternalRecord(any()) } returns false
        coEvery { habitRepository.getCountForHabitToday(any(), any(), any()) } returns 0
        coEvery { habitRepository.insertProofLog(any()) } returns 42L
        coEvery { userPreferencesRepository.getOffRampState() } returns OffRampState()
        coEvery { userPreferencesRepository.getStreakState() } returns StreakState()

        updateStreakUseCase = UpdateStreakAndRestPassUseCase(userPreferencesRepository, timeProvider)
        awardUseCase = AwardReclaimedPointsUseCase(
            habitRepository = habitRepository,
            userPreferencesRepository = userPreferencesRepository,
            updateStreakAndRestPassUseCase = updateStreakUseCase,
            timeProvider = timeProvider
        )
    }

    @Test
    fun `15-minute reading awards 30 base RP without off-ramp bonus`() = runTest {
        val result = awardUseCase(
            AwardRpRequest(
                habitType = HabitType.READ,
                durationMins = 15,
                takeawayNote = "Finished chapter 3 of Dune."
            )
        )

        assertTrue(result is AwardRpResult.Awarded)
        val awarded = result as AwardRpResult.Awarded
        assertEquals(15, awarded.proofLog.pointsEarned)
        assertFalse(awarded.proofLog.offRampBonus)
        assertEquals(1, awarded.streakUpdate.streakState.currentStreak)
        coVerify(exactly = 1) { userPreferencesRepository.addBankedMinutes(15) }
    }

    @Test
    fun `30-minute reading with active off-ramp awards 40 base plus 15 bonus RP and clears off-ramp`() = runTest {
        coEvery { userPreferencesRepository.getOffRampState() } returns OffRampState(
            isPending = true,
            expiresAtMillis = nowMillis + 10 * 60_000L
        )

        val result = awardUseCase(
            AwardRpRequest(
                habitType = HabitType.READ,
                durationMins = 30,
                takeawayNote = "Deep focus session!"
            )
        )

        assertTrue(result is AwardRpResult.Awarded)
        val awarded = result as AwardRpResult.Awarded
        assertEquals(35, awarded.proofLog.pointsEarned)
        assertTrue(awarded.proofLog.offRampBonus)
        coVerify(exactly = 1) { userPreferencesRepository.clearOffRampPending() }
        coVerify(exactly = 1) { userPreferencesRepository.addBankedMinutes(35) }
    }

    @Test
    fun `expired off-ramp does not grant bonus RP`() = runTest {
        coEvery { userPreferencesRepository.getOffRampState() } returns OffRampState(
            isPending = true,
            expiresAtMillis = nowMillis - 1_000L
        )

        val result = awardUseCase(
            AwardRpRequest(habitType = HabitType.READ, durationMins = 15)
        )

        assertTrue(result is AwardRpResult.Awarded)
        val awarded = result as AwardRpResult.Awarded
        assertEquals(15, awarded.proofLog.pointsEarned)
        assertFalse(awarded.proofLog.offRampBonus)
    }

    @Test
    fun `reading daily cap of 1x per day rejects second claim`() = runTest {
        coEvery { habitRepository.getCountForHabitToday(HabitType.READ, any(), any()) } returns 1

        val result = awardUseCase(
            AwardRpRequest(habitType = HabitType.READ, durationMins = 20)
        )

        assertTrue(result is AwardRpResult.DailyLimitReached)
        assertEquals(1, (result as AwardRpResult.DailyLimitReached).dailyLimit)
    }

    @Test
    fun `quick reset allows 2x per day and blocks 3rd claim`() = runTest {
        coEvery { habitRepository.getCountForHabitToday(HabitType.QUICK_RESET, any(), any()) } returns 1
        val second = awardUseCase(AwardRpRequest(habitType = HabitType.QUICK_RESET, durationMins = 2))
        assertTrue(second is AwardRpResult.Awarded)
        assertEquals(10, (second as AwardRpResult.Awarded).proofLog.pointsEarned)

        coEvery { habitRepository.getCountForHabitToday(HabitType.QUICK_RESET, any(), any()) } returns 2
        val third = awardUseCase(AwardRpRequest(habitType = HabitType.QUICK_RESET, durationMins = 2))
        assertTrue(third is AwardRpResult.DailyLimitReached)
    }

    @Test
    fun `reading shorter than 15 minutes returns ThresholdNotMet`() = runTest {
        val result = awardUseCase(
            AwardRpRequest(habitType = HabitType.READ, durationMins = 10)
        )
        assertTrue(result is AwardRpResult.ThresholdNotMet)
        assertEquals(15, (result as AwardRpResult.ThresholdNotMet).requiredMins)
    }

    @Test
    fun `duplicate external record ID is rejected`() = runTest {
        coEvery { habitRepository.hasExternalRecord("hc-uuid-123") } returns true

        val result = awardUseCase(
            AwardRpRequest(
                habitType = HabitType.MOVE,
                durationMins = 25,
                externalRecordId = "hc-uuid-123"
            )
        )
        assertEquals(AwardRpResult.DuplicateRecord, result)
    }
}
