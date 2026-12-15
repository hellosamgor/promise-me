package com.promiseme.feature.proof.breathe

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

enum class BreatheStage {
    READY,
    BREATHING,
    PAUSED_LEFT_APP,
    CELEBRATION
}

enum class BreathPhase(val label: String, val targetScale: Float) {
    INHALE("Breathe In", 1.0f),
    HOLD_IN("Hold", 1.0f),
    EXHALE("Breathe Out", 0.55f),
    HOLD_OUT("Hold", 0.55f)
}

@Immutable
data class BreatheUiState(
    val stage: BreatheStage = BreatheStage.READY,
    val remainingSeconds: Int = TOTAL_DURATION_SECONDS,
    val phase: BreathPhase = BreathPhase.INHALE,
    val isOffRampBonusActive: Boolean = false,
    val earnedMinutes: Int = 0,
    val offRampBonusApplied: Boolean = false,
    val updatedStreak: Int = 0,
    val statusNote: String? = null
) {
    val formattedRemaining: String get() = "00:%02d".format(remainingSeconds)

    companion object {
        const val TOTAL_DURATION_SECONDS = 60
    }
}

@HiltViewModel
class BreatheHydrateViewModel @Inject constructor(
    private val awardReclaimedPointsUseCase: AwardReclaimedPointsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(BreatheUiState())
    val uiState: StateFlow<BreatheUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var elapsedSeconds: Int = 0
    private var completionSubmitted: Boolean = false

    init {
        viewModelScope.launch {
            val offRamp = userPreferencesRepository.getOffRampState()
            _uiState.update {
                it.copy(isOffRampBonusActive = offRamp.isActive(timeProvider.nowMillis()))
            }
        }
    }

    fun startSession() {
        if (_uiState.value.stage == BreatheStage.BREATHING) return
        elapsedSeconds = 0
        completionSubmitted = false
        _uiState.update {
            it.copy(
                stage = BreatheStage.BREATHING,
                remainingSeconds = BreatheUiState.TOTAL_DURATION_SECONDS,
                phase = BreathPhase.INHALE,
                statusNote = null
            )
        }
        launchBreathingLoop()
    }

    fun resumeSession() {
        if (_uiState.value.stage != BreatheStage.PAUSED_LEFT_APP) return
        _uiState.update {
            it.copy(
                stage = BreatheStage.BREATHING,
                statusNote = null
            )
        }
        launchBreathingLoop()
    }

    /**
     * Anti-cheat guard: if the user leaves Promise-Me while the screen is ON (e.g. back to TikTok),
     * pause the 60-second breathing session immediately so it cannot be farmed in the background.
     */
    fun onHostStopped(isScreenInteractive: Boolean) {
        if (_uiState.value.stage != BreatheStage.BREATHING) return
        if (isScreenInteractive) {
            timerJob?.cancel()
            _uiState.update {
                it.copy(
                    stage = BreatheStage.PAUSED_LEFT_APP,
                    statusNote = "Paused while you switched apps — stay here for a calm 1-minute reset."
                )
            }
        }
    }

    private fun launchBreathingLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && elapsedSeconds < BreatheUiState.TOTAL_DURATION_SECONDS) {
                val cycleSec = elapsedSeconds % 16
                val phase = when {
                    cycleSec < 4 -> BreathPhase.INHALE
                    cycleSec < 8 -> BreathPhase.HOLD_IN
                    cycleSec < 12 -> BreathPhase.EXHALE
                    else -> BreathPhase.HOLD_OUT
                }
                _uiState.update {
                    it.copy(
                        remainingSeconds = (BreatheUiState.TOTAL_DURATION_SECONDS - elapsedSeconds).coerceAtLeast(0),
                        phase = phase
                    )
                }
                delay(1_000L)
                elapsedSeconds++
            }
            if (isActive && !completionSubmitted) {
                completionSubmitted = true
                completeSession()
            }
        }
    }

    fun cancelSession() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                stage = BreatheStage.READY,
                remainingSeconds = BreatheUiState.TOTAL_DURATION_SECONDS
            )
        }
    }

    private suspend fun completeSession() {
        val result = awardReclaimedPointsUseCase(
            AwardRpRequest(
                habitType = HabitType.QUICK_RESET,
                durationMins = 1
            )
        )
        when (result) {
            is AwardRpResult.Awarded -> {
                _uiState.update {
                    it.copy(
                        stage = BreatheStage.CELEBRATION,
                        remainingSeconds = 0,
                        earnedMinutes = result.proofLog.pointsEarned,
                        offRampBonusApplied = result.proofLog.offRampBonus,
                        updatedStreak = result.streakUpdate.streakState.currentStreak,
                        statusNote = "Grab a sip of water — your nervous system just reset!"
                    )
                }
            }
            is AwardRpResult.DailyLimitReached -> {
                _uiState.update {
                    it.copy(
                        stage = BreatheStage.CELEBRATION,
                        remainingSeconds = 0,
                        earnedMinutes = 0,
                        statusNote = "Nice calm reset! You already claimed today's Quick Reset bonus (${result.dailyLimit}x/day)."
                    )
                }
            }
            is AwardRpResult.ThresholdNotMet,
            AwardRpResult.DuplicateRecord -> {
                _uiState.update { it.copy(stage = BreatheStage.CELEBRATION) }
            }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}
