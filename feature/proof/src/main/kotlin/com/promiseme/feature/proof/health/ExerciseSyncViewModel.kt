package com.promiseme.feature.proof.health

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promiseme.core.domain.usecase.AwardReclaimedPointsUseCase
import com.promiseme.core.domain.usecase.AwardRpRequest
import com.promiseme.core.domain.usecase.AwardRpResult
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

enum class ExerciseStage {
    READY,
    FALLBACK_RUNNING,
    FALLBACK_PAUSED_LEFT_APP,
    CELEBRATION
}

@Immutable
data class ExerciseSyncUiState(
    val stage: ExerciseStage = ExerciseStage.READY,
    val availability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val hasHealthPermission: Boolean = false,
    val isSyncing: Boolean = false,
    val targetDurationMins: Int = 15,
    val remainingSeconds: Int = 15 * 60,
    val sessionSteps: Int = 0,
    val hasStepSensor: Boolean = false,
    val isOffRampBonusActive: Boolean = false,
    val earnedPoints: Int = 0,
    val offRampBonusApplied: Boolean = false,
    val updatedStreak: Int = 0,
    val statusNote: String? = null
) {
    val formattedRemaining: String
        get() {
            val mins = remainingSeconds / 60
            val secs = remainingSeconds % 60
            return "%02d:%02d".format(mins, secs)
        }

    val progress: Float
        get() {
            val total = (targetDurationMins * 60).coerceAtLeast(1)
            return ((total - remainingSeconds).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

@HiltViewModel
class ExerciseSyncViewModel @Inject constructor(
    private val exerciseDataSource: ExerciseDataSource,
    private val awardReclaimedPointsUseCase: AwardReclaimedPointsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider,
    private val elapsedRealtimeProvider: ElapsedRealtimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExerciseSyncUiState())
    val uiState: StateFlow<ExerciseSyncUiState> = _uiState.asStateFlow()

    val requiredPermissions: Set<String> get() = exerciseDataSource.requiredPermissions

    private var timerJob: Job? = null
    private var awayGraceJob: Job? = null
    private var segmentStartElapsedMillis: Long = 0L
    private var accumulatedElapsedSeconds: Int = 0
    private var baselineStepCounterValue: Float? = null
    private var completionSubmitted: Boolean = false

    init {
        refreshStatus()
    }

    fun refreshStatus() {
        viewModelScope.launch {
            val availability = exerciseDataSource.getAvailability()
            val hasPerm = exerciseDataSource.hasExercisePermission()
            val offRamp = userPreferencesRepository.getOffRampState()
            _uiState.update {
                it.copy(
                    availability = availability,
                    hasHealthPermission = hasPerm,
                    isOffRampBonusActive = offRamp.isActive(timeProvider.nowMillis())
                )
            }
        }
    }

    fun onPermissionsResult(granted: Set<String>) {
        val allGranted = requiredPermissions.all { it in granted }
        _uiState.update { it.copy(hasHealthPermission = allGranted) }
        if (allGranted) {
            syncHealthConnectSessions()
        }
    }

    fun syncHealthConnectSessions() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusNote = null) }
            val zone = ZoneId.systemDefault()
            val today = timeProvider.today()
            val startOfDay = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val endOfDay = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

            val sessions = exerciseDataSource.readTodayExerciseSessions(startOfDay, endOfDay)
            val eligible = sessions.firstOrNull { it.durationMins >= HabitType.MOVE.minDurationMins }
            if (eligible == null) {
                val message = if (sessions.isEmpty()) {
                    "No Health Connect workouts logged today yet. You can also use the built-in Movement Timer below!"
                } else {
                    "Found a ${sessions.first().durationMins}-min workout — 15+ minutes qualifies for Exercise RP."
                }
                _uiState.update { it.copy(isSyncing = false, statusNote = message) }
                return@launch
            }

            val result = awardReclaimedPointsUseCase(
                AwardRpRequest(
                    habitType = HabitType.MOVE,
                    durationMins = eligible.durationMins,
                    externalRecordId = eligible.externalRecordId
                )
            )
            handleAwardResult(result, sourceLabel = eligible.title)
        }
    }

    fun selectFallbackDuration(mins: Int) {
        if (_uiState.value.stage != ExerciseStage.READY) return
        _uiState.update {
            it.copy(
                targetDurationMins = mins,
                remainingSeconds = mins * 60
            )
        }
    }

    fun setStepSensorAvailable(available: Boolean) {
        _uiState.update { it.copy(hasStepSensor = available) }
    }

    fun onRawStepCounterEvent(totalStepsSinceBoot: Float) {
        if (_uiState.value.stage != ExerciseStage.FALLBACK_RUNNING) return
        val base = baselineStepCounterValue
        if (base == null) {
            baselineStepCounterValue = totalStepsSinceBoot
        } else {
            val delta = (totalStepsSinceBoot - base).toInt().coerceAtLeast(0)
            _uiState.update { it.copy(sessionSteps = delta) }
        }
    }

    fun startFallbackWorkout() {
        if (_uiState.value.stage == ExerciseStage.FALLBACK_RUNNING) return
        awayGraceJob?.cancel()
        accumulatedElapsedSeconds = 0
        baselineStepCounterValue = null
        completionSubmitted = false
        segmentStartElapsedMillis = elapsedRealtimeProvider.elapsedRealtimeMillis()
        _uiState.update {
            it.copy(
                stage = ExerciseStage.FALLBACK_RUNNING,
                remainingSeconds = it.targetDurationMins * 60,
                sessionSteps = 0,
                statusNote = null
            )
        }
        launchElapsedTimer()
    }

    fun resumeFallbackWorkout() {
        if (_uiState.value.stage != ExerciseStage.FALLBACK_PAUSED_LEFT_APP) return
        awayGraceJob?.cancel()
        segmentStartElapsedMillis = elapsedRealtimeProvider.elapsedRealtimeMillis()
        _uiState.update {
            it.copy(
                stage = ExerciseStage.FALLBACK_RUNNING,
                statusNote = null
            )
        }
        launchElapsedTimer()
    }

    fun cancelFallbackWorkout() {
        timerJob?.cancel()
        awayGraceJob?.cancel()
        segmentStartElapsedMillis = 0L
        accumulatedElapsedSeconds = 0
        _uiState.update {
            it.copy(
                stage = ExerciseStage.READY,
                remainingSeconds = it.targetDurationMins * 60,
                statusNote = "Session paused. Ready whenever you want to move!"
            )
        }
    }

    /**
     * Anti-cheat check matching Focused Reading:
     * - Screen OFF ([isScreenInteractive] == false): locked in pocket while moving -> keep running!
     * - Screen ON ([isScreenInteractive] == true): user switched to another app -> pause after 15s grace.
     */
    fun onHostStopped(isScreenInteractive: Boolean) {
        if (_uiState.value.stage != ExerciseStage.FALLBACK_RUNNING) return
        if (!isScreenInteractive) return

        awayGraceJob?.cancel()
        awayGraceJob = viewModelScope.launch {
            delay(AWAY_GRACE_PERIOD_MILLIS)
            if (_uiState.value.stage == ExerciseStage.FALLBACK_RUNNING) {
                // Freeze accumulated time at the moment they left (excluding the 15s grace away)
                val segElapsed = ((elapsedRealtimeProvider.elapsedRealtimeMillis() - segmentStartElapsedMillis) / 1_000L)
                    .toInt()
                    .coerceAtLeast(0)
                val validSeg = (segElapsed - (AWAY_GRACE_PERIOD_MILLIS / 1_000L).toInt()).coerceAtLeast(0)
                accumulatedElapsedSeconds += validSeg
                segmentStartElapsedMillis = 0L
                timerJob?.cancel()

                val totalSeconds = _uiState.value.targetDurationMins * 60
                val remaining = (totalSeconds - accumulatedElapsedSeconds).coerceAtLeast(1)
                _uiState.update {
                    it.copy(
                        stage = ExerciseStage.FALLBACK_PAUSED_LEFT_APP,
                        remainingSeconds = remaining,
                        statusNote = "Paused while you switched apps — lock your screen in your pocket to keep moving!"
                    )
                }
            }
        }
    }

    /**
     * Re-syncs remaining time using monotonic [SystemClock.elapsedRealtime] when returning
     * from locked screen / pocket so the workout timer never drifts.
     */
    fun onHostResumed() {
        awayGraceJob?.cancel()
        if (_uiState.value.stage == ExerciseStage.FALLBACK_RUNNING) {
            recomputeRemainingFromElapsedClock()
        } else if (_uiState.value.stage == ExerciseStage.READY) {
            refreshStatus()
        }
    }

    private fun launchElapsedTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.stage == ExerciseStage.FALLBACK_RUNNING) {
                delay(1_000L)
                recomputeRemainingFromElapsedClock()
            }
        }
    }

    private fun recomputeRemainingFromElapsedClock() {
        if (segmentStartElapsedMillis <= 0L) return
        val totalSeconds = _uiState.value.targetDurationMins * 60
        val currentSegmentSec = ((elapsedRealtimeProvider.elapsedRealtimeMillis() - segmentStartElapsedMillis) / 1_000L)
            .toInt()
            .coerceAtLeast(0)
        val totalElapsed = accumulatedElapsedSeconds + currentSegmentSec
        val remaining = (totalSeconds - totalElapsed).coerceAtLeast(0)

        if (remaining == 0) {
            timerJob?.cancel()
            awayGraceJob?.cancel()
            if (!completionSubmitted) {
                completionSubmitted = true
                completeFallbackWorkout()
            }
        } else {
            _uiState.update { it.copy(remainingSeconds = remaining) }
        }
    }

    private fun completeFallbackWorkout() {
        val duration = _uiState.value.targetDurationMins
        viewModelScope.launch {
            val result = awardReclaimedPointsUseCase(
                AwardRpRequest(
                    habitType = HabitType.MOVE,
                    durationMins = duration
                )
            )
            handleAwardResult(result, sourceLabel = "$duration-min Movement Session")
        }
    }

    private fun handleAwardResult(result: AwardRpResult, sourceLabel: String) {
        when (result) {
            is AwardRpResult.Awarded -> {
                _uiState.update {
                    it.copy(
                        stage = ExerciseStage.CELEBRATION,
                        isSyncing = false,
                        earnedPoints = result.proofLog.pointsEarned,
                        offRampBonusApplied = result.proofLog.offRampBonus,
                        updatedStreak = result.streakUpdate.streakState.currentStreak,
                        statusNote = result.streakUpdate.empathyMessage ?: "$sourceLabel verified!"
                    )
                }
            }
            AwardRpResult.DuplicateRecord -> {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusNote = "Already synced \"$sourceLabel\" today — your RP is safely banked!"
                    )
                }
            }
            is AwardRpResult.DailyLimitReached -> {
                _uiState.update {
                    it.copy(
                        stage = ExerciseStage.CELEBRATION,
                        isSyncing = false,
                        earnedPoints = 0,
                        statusNote = "Great extra movement! You already claimed today's Exercise RP cap (${result.dailyLimit}x/day)."
                    )
                }
            }
            is AwardRpResult.ThresholdNotMet -> {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusNote = "Move for at least ${result.requiredMins} minutes to claim Exercise RP."
                    )
                }
            }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        awayGraceJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val AWAY_GRACE_PERIOD_MILLIS = 15_000L
    }
}
