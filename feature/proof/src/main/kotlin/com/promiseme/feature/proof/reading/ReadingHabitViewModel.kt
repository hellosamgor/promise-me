package com.promiseme.feature.proof.reading

import androidx.compose.foundation.text.input.TextFieldState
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
import javax.inject.Inject

enum class ReadingStage {
    SETUP,
    FOCUSING,
    PAUSED_LEFT_APP,
    TAKEAWAY,
    CELEBRATION
}

@Immutable
data class ReadingUiState(
    val stage: ReadingStage = ReadingStage.SETUP,
    val targetDurationMins: Int = 15,
    val remainingSeconds: Int = 15 * 60,
    val isOffRampBonusActive: Boolean = false,
    val earnedPoints: Int = 0,
    val offRampBonusApplied: Boolean = false,
    val updatedStreak: Int = 0,
    val restPassEarned: Boolean = false,
    val statusNote: String? = null,
    val isSubmitting: Boolean = false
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
class ReadingHabitViewModel @Inject constructor(
    private val awardReclaimedPointsUseCase: AwardReclaimedPointsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReadingUiState())
    val uiState: StateFlow<ReadingUiState> = _uiState.asStateFlow()

    val takeawayTextFieldState = TextFieldState()

    private var timerJob: Job? = null
    private var awayGraceJob: Job? = null
    private var lastTickEpochMillis: Long = 0L

    init {
        viewModelScope.launch {
            val offRamp = userPreferencesRepository.getOffRampState()
            _uiState.update {
                it.copy(isOffRampBonusActive = offRamp.isActive(timeProvider.nowMillis()))
            }
        }
    }

    fun selectDuration(mins: Int) {
        if (_uiState.value.stage != ReadingStage.SETUP) return
        _uiState.update {
            it.copy(
                targetDurationMins = mins,
                remainingSeconds = mins * 60
            )
        }
    }

    fun startFocusTimer() {
        awayGraceJob?.cancel()
        _uiState.update {
            it.copy(
                stage = ReadingStage.FOCUSING,
                statusNote = null
            )
        }
        launchTicker()
    }

    fun resumeFocusTimer() {
        if (_uiState.value.stage != ReadingStage.PAUSED_LEFT_APP) return
        startFocusTimer()
    }

    /**
     * Called when the Reading screen enters ON_STOP.
     * - If screen is OFF ([isScreenInteractive] == false): user locked their phone to read -> keep running!
     * - If screen is ON ([isScreenInteractive] == true): user switched to another app -> start 15s grace timer.
     */
    fun onHostStopped(isScreenInteractive: Boolean) {
        if (_uiState.value.stage != ReadingStage.FOCUSING) return
        if (!isScreenInteractive) {
            // Screen is off — this is the ideal reading state!
            return
        }
        awayGraceJob?.cancel()
        awayGraceJob = viewModelScope.launch {
            delay(AWAY_GRACE_PERIOD_MILLIS)
            if (_uiState.value.stage == ReadingStage.FOCUSING) {
                timerJob?.cancel()
                _uiState.update {
                    it.copy(
                        stage = ReadingStage.PAUSED_LEFT_APP,
                        statusNote = "Paused while you stepped away — ready to pick back up?"
                    )
                }
            }
        }
    }

    /**
     * Called when the Reading screen returns to ON_RESUME.
     * Cancels any pending 15s away-grace pause and catches up wall-clock elapsed time
     * if the device slept while locked.
     */
    fun onHostResumed() {
        awayGraceJob?.cancel()
        if (_uiState.value.stage == ReadingStage.FOCUSING && lastTickEpochMillis > 0L) {
            val elapsedSec = ((timeProvider.nowMillis() - lastTickEpochMillis) / 1000L).toInt()
            if (elapsedSec > 1) {
                advanceBySeconds(elapsedSec)
            }
        }
    }

    fun submitTakeaway() {
        val state = _uiState.value
        if (state.isSubmitting) return
        val note = takeawayTextFieldState.text.toString().trim()
        if (note.length < MIN_TAKEAWAY_CHARS) {
            _uiState.update {
                it.copy(statusNote = "Add a quick sentence (at least $MIN_TAKEAWAY_CHARS characters) about what you read.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, statusNote = null) }
            val result = awardReclaimedPointsUseCase(
                AwardRpRequest(
                    habitType = HabitType.READ,
                    durationMins = state.targetDurationMins,
                    takeawayNote = note
                )
            )
            when (result) {
                is AwardRpResult.Awarded -> {
                    _uiState.update {
                        it.copy(
                            stage = ReadingStage.CELEBRATION,
                            isSubmitting = false,
                            earnedPoints = result.proofLog.pointsEarned,
                            offRampBonusApplied = result.proofLog.offRampBonus,
                            updatedStreak = result.streakUpdate.streakState.currentStreak,
                            restPassEarned = result.streakUpdate.restPassEarned,
                            statusNote = result.streakUpdate.empathyMessage
                        )
                    }
                }
                is AwardRpResult.DailyLimitReached -> {
                    _uiState.update {
                        it.copy(
                            stage = ReadingStage.CELEBRATION,
                            isSubmitting = false,
                            earnedPoints = 0,
                            statusNote = "Awesome extra reading! You already claimed today's Reading RP cap (${result.dailyLimit}x/day)."
                        )
                    }
                }
                is AwardRpResult.ThresholdNotMet -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            statusNote = "Read at least ${result.requiredMins} minutes to claim Reading RP."
                        )
                    }
                }
                AwardRpResult.DuplicateRecord -> {
                    _uiState.update { it.copy(isSubmitting = false) }
                }
            }
        }
    }

    private fun launchTicker() {
        timerJob?.cancel()
        lastTickEpochMillis = timeProvider.nowMillis()
        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.remainingSeconds > 0) {
                delay(1_000L)
                val now = timeProvider.nowMillis()
                val deltaSec = ((now - lastTickEpochMillis) / 1000L).toInt().coerceAtLeast(1)
                lastTickEpochMillis = now
                advanceBySeconds(deltaSec)
            }
        }
    }

    private fun advanceBySeconds(seconds: Int) {
        val nextRemaining = (_uiState.value.remainingSeconds - seconds).coerceAtLeast(0)
        if (nextRemaining == 0) {
            timerJob?.cancel()
            _uiState.update {
                it.copy(
                    remainingSeconds = 0,
                    stage = ReadingStage.TAKEAWAY,
                    statusNote = null
                )
            }
        } else {
            _uiState.update { it.copy(remainingSeconds = nextRemaining) }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        awayGraceJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val AWAY_GRACE_PERIOD_MILLIS = 15_000L
        const val MIN_TAKEAWAY_CHARS = 8
    }
}
