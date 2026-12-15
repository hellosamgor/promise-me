package com.promiseme.core.domain.usecase

import app.cash.turbine.test
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class UpdateStreakAndRestPassUseCaseTest {

    private class FakeTimeProvider(var currentDate: LocalDate) : TimeProvider {
        override fun nowMillis(): Long = 1_795_000_000_000L
        override fun today(): LocalDate = currentDate
    }

    private class FakeUserPreferencesRepository(
        initialStreak: StreakState = StreakState()
    ) : UserPreferencesRepository {
        val streakFlow = MutableStateFlow(initialStreak)
        private val offRampFlow = MutableStateFlow(OffRampState())
        private val bankedFlow = MutableStateFlow(0)
        private val sharedLimitFlow = MutableStateFlow(true)

        override val isOnboardingCompleted: Flow<Boolean> = MutableStateFlow(true)
        override val isAgeVerified: Flow<Boolean> = MutableStateFlow(true)
        override val isDarkModeEnabled: Flow<Boolean?> = MutableStateFlow(false)
        override val streakState: Flow<StreakState> = streakFlow
        override val offRampState: Flow<OffRampState> = offRampFlow
        override val bankedMinutes: Flow<Int> = bankedFlow
        override val isSharedLimitEnabled: Flow<Boolean> = sharedLimitFlow

        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
        override suspend fun setAgeVerified(verified: Boolean) = Unit
        override suspend fun setDarkModeEnabled(enabled: Boolean?) = Unit
        override suspend fun getStreakState(): StreakState = streakFlow.value
        override suspend fun updateStreakState(state: StreakState) {
            streakFlow.value = state
        }
        override suspend fun getOffRampState(): OffRampState = offRampFlow.value
        override suspend fun setOffRampPending(expiresAtMillis: Long) {
            offRampFlow.value = OffRampState(true, expiresAtMillis)
        }
        override suspend fun clearOffRampPending() {
            offRampFlow.value = OffRampState(false, 0L)
        }
        override suspend fun getBankedMinutes(): Int = bankedFlow.value
        override suspend fun addBankedMinutes(minutes: Int) {
            bankedFlow.value += minutes
        }
        override suspend fun spendBankedMinutes(minutes: Int): Int {
            val spent = minutes.coerceAtMost(bankedFlow.value)
            bankedFlow.value -= spent
            return spent
        }
        override suspend fun getSharedLimitEnabled(): Boolean = sharedLimitFlow.value
        override suspend fun setSharedLimitEnabled(enabled: Boolean) {
            sharedLimitFlow.value = enabled
        }
        override suspend fun getDailyUsedViewSeconds(dateKey: String, trackingKey: String): Int = 0
        override suspend fun setDailyUsedViewSeconds(dateKey: String, trackingKey: String, seconds: Int) = Unit
    }

    @Test
    fun `first verified habit increments streak to 1 and emits via StateFlow`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val clock = FakeTimeProvider(LocalDate.of(2026, 11, 20))
        val useCase = UpdateStreakAndRestPassUseCase(repo, clock)

        repo.streakState.test {
            assertEquals(0, awaitItem().currentStreak)

            val result = useCase.recordVerifiedHabit(pointsEarned = 30)
            assertTrue(result.streakIncremented)
            assertFalse(result.restPassEarned)

            val emitted = awaitItem()
            assertEquals(1, emitted.currentStreak)
            assertEquals(30, emitted.totalReclaimedPoints)
            assertEquals("2026-11-20", emitted.lastVerifiedDate)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `second habit on same calendar day adds RP without double incrementing streak`() = runTest {
        val repo = FakeUserPreferencesRepository(
            StreakState(currentStreak = 3, restPassesBanked = 0, lastVerifiedDate = "2026-11-20", totalReclaimedPoints = 90)
        )
        val clock = FakeTimeProvider(LocalDate.of(2026, 11, 20))
        val useCase = UpdateStreakAndRestPassUseCase(repo, clock)

        val result = useCase.recordVerifiedHabit(pointsEarned = 15)
        assertFalse(result.streakIncremented)
        assertEquals(3, result.streakState.currentStreak)
        assertEquals(105, result.streakState.totalReclaimedPoints)
    }

    @Test
    fun `5th and 10th consecutive days bank Rest Passes up to cap of 2`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val clock = FakeTimeProvider(LocalDate.of(2026, 11, 1))
        val useCase = UpdateStreakAndRestPassUseCase(repo, clock)

        for (day in 1..15) {
            clock.currentDate = LocalDate.of(2026, 11, day)
            val result = useCase.recordVerifiedHabit(pointsEarned = 30)
            when (day) {
                5 -> {
                    assertTrue(result.restPassEarned)
                    assertEquals(1, result.streakState.restPassesBanked)
                }
                10 -> {
                    assertTrue(result.restPassEarned)
                    assertEquals(2, result.streakState.restPassesBanked)
                }
                15 -> {
                    // Capped at 2 banked Rest Passes
                    assertFalse(result.restPassEarned)
                    assertEquals(2, result.streakState.restPassesBanked)
                }
            }
        }
        assertEquals(15, repo.streakFlow.value.currentStreak)
    }

    @Test
    fun `missed calendar day automatically consumes banked Rest Pass and keeps streak intact`() = runTest {
        val repo = FakeUserPreferencesRepository(
            StreakState(
                currentStreak = 6,
                restPassesBanked = 1,
                lastVerifiedDate = "2026-11-18",
                totalReclaimedPoints = 200
            )
        )
        // Today is Nov 20 -> Nov 19 was missed (1 missed day)
        val clock = FakeTimeProvider(LocalDate.of(2026, 11, 20))
        val useCase = UpdateStreakAndRestPassUseCase(repo, clock)

        val result = useCase.evaluateDayRollover()
        assertEquals(1, result.restPassesConsumed)
        assertFalse(result.streakReset)
        assertEquals(6, result.streakState.currentStreak)
        assertEquals(0, result.streakState.restPassesBanked)
        assertEquals("2026-11-19", result.streakState.lastVerifiedDate)
        assertNotNull(result.empathyMessage)
    }

    @Test
    fun `missed calendar day with zero Rest Passes resets streak gracefully`() = runTest {
        val repo = FakeUserPreferencesRepository(
            StreakState(
                currentStreak = 4,
                restPassesBanked = 0,
                lastVerifiedDate = "2026-11-18",
                totalReclaimedPoints = 120
            )
        )
        val clock = FakeTimeProvider(LocalDate.of(2026, 11, 20))
        val useCase = UpdateStreakAndRestPassUseCase(repo, clock)

        val result = useCase.evaluateDayRollover()
        assertTrue(result.streakReset)
        assertEquals(0, result.streakState.currentStreak)
        assertEquals(0, result.restPassesConsumed)
        assertNotNull(result.empathyMessage)
    }
}
