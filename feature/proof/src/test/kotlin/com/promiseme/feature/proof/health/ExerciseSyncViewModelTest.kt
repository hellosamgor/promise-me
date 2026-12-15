package com.promiseme.feature.proof.health

import com.promiseme.core.domain.usecase.AwardReclaimedPointsUseCase
import com.promiseme.core.domain.usecase.UpdateStreakAndRestPassUseCase
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseSyncViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var habitRepository: HabitRepository
    private lateinit var userPrefs: UserPreferencesRepository
    private lateinit var timeProvider: TimeProvider
    private var fakeElapsedMillis: Long = 10_000L

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        habitRepository = mockk(relaxed = true)
        userPrefs = mockk(relaxed = true)
        val today = LocalDate.of(2026, 12, 14)
        val nowMillis = today.atTime(14, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        timeProvider = object : TimeProvider {
            override fun nowMillis(): Long = nowMillis
            override fun today(): LocalDate = today
        }
        coEvery { userPrefs.getOffRampState() } returns OffRampState()
        coEvery { userPrefs.getStreakState() } returns StreakState()
        coEvery { habitRepository.getCountForHabitToday(any(), any(), any()) } returns 0
        coEvery { habitRepository.insertProofLog(any()) } returns 1L
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `syncs eligible Health Connect workout once and deduplicates repeat sync`() = runTest {
        val syncedIds = mutableSetOf<String>()
        coEvery { habitRepository.hasExternalRecord(any()) } answers { firstArg<String>() in syncedIds }
        coEvery { habitRepository.insertProofLog(any()) } answers {
            val log = firstArg<ProofLog>()
            log.externalRecordId?.let { syncedIds.add(it) }
            1L
        }

        val dataSource = object : ExerciseDataSource {
            override val requiredPermissions = setOf("READ_EXERCISE")
            override fun getAvailability() = HealthConnectAvailability.AVAILABLE
            override suspend fun hasExercisePermission() = true
            override suspend fun readTodayExerciseSessions(startOfDayMillis: Long, endOfDayMillis: Long) =
                listOf(ExerciseSessionSummary("hc-rec-123", "Morning Run", 20, endOfDayMillis))
        }

        val viewModel = buildViewModel(dataSource)
        advanceUntilIdle()

        viewModel.syncHealthConnectSessions()
        advanceUntilIdle()

        assertEquals(ExerciseStage.CELEBRATION, viewModel.uiState.value.stage)
        assertEquals(15, viewModel.uiState.value.earnedPoints)

        // Second sync of the same record should deduplicate without inserting again
        viewModel.syncHealthConnectSessions()
        advanceUntilIdle()
        coVerify(exactly = 1) { habitRepository.insertProofLog(match { it.habitType == HabitType.MOVE }) }
    }

    @Test
    fun `fallback timer uses elapsedRealtime clock across screen-off resume`() = runTest {
        val dataSource = object : ExerciseDataSource {
            override val requiredPermissions = setOf("READ_EXERCISE")
            override fun getAvailability() = HealthConnectAvailability.UNAVAILABLE
            override suspend fun hasExercisePermission() = false
            override suspend fun readTodayExerciseSessions(startOfDayMillis: Long, endOfDayMillis: Long) =
                emptyList<ExerciseSessionSummary>()
        }

        val viewModel = buildViewModel(dataSource)
        advanceUntilIdle()

        viewModel.selectFallbackDuration(15)
        viewModel.startFallbackWorkout()
        assertEquals(ExerciseStage.FALLBACK_RUNNING, viewModel.uiState.value.stage)

        // Simulate phone locked in pocket for full 15 minutes (900_000 ms)
        fakeElapsedMillis += 15L * 60L * 1_000L
        viewModel.onHostResumed()
        advanceUntilIdle()

        assertEquals(ExerciseStage.CELEBRATION, viewModel.uiState.value.stage)
        assertEquals(15, viewModel.uiState.value.earnedPoints)
        assertTrue(viewModel.uiState.value.statusNote?.contains("15-min") == true)
    }

    @Test
    fun `fallback timer pauses if user leaves app with screen ON for over 15s`() = runTest {
        val dataSource = object : ExerciseDataSource {
            override val requiredPermissions = setOf("READ_EXERCISE")
            override fun getAvailability() = HealthConnectAvailability.UNAVAILABLE
            override suspend fun hasExercisePermission() = false
            override suspend fun readTodayExerciseSessions(startOfDayMillis: Long, endOfDayMillis: Long) =
                emptyList<ExerciseSessionSummary>()
        }

        val viewModel = buildViewModel(dataSource)
        advanceUntilIdle()

        viewModel.selectFallbackDuration(15)
        viewModel.startFallbackWorkout()

        // User switches to TikTok with screen ON
        viewModel.onHostStopped(isScreenInteractive = true)
        fakeElapsedMillis += 16_000L
        advanceTimeBy(16_000L)

        assertEquals(ExerciseStage.FALLBACK_PAUSED_LEFT_APP, viewModel.uiState.value.stage)
    }

    private fun buildViewModel(dataSource: ExerciseDataSource): ExerciseSyncViewModel {
        val updateStreak = UpdateStreakAndRestPassUseCase(userPrefs, timeProvider)
        val awardUseCase = AwardReclaimedPointsUseCase(habitRepository, userPrefs, updateStreak, timeProvider)
        val elapsedProvider = object : ElapsedRealtimeProvider {
            override fun elapsedRealtimeMillis(): Long = fakeElapsedMillis
        }
        return ExerciseSyncViewModel(
            exerciseDataSource = dataSource,
            awardReclaimedPointsUseCase = awardUseCase,
            userPreferencesRepository = userPrefs,
            timeProvider = timeProvider,
            elapsedRealtimeProvider = elapsedProvider
        )
    }
}
