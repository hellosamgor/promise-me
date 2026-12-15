package com.promiseme.feature.proof.pose

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promiseme.core.domain.pose.PoseCoachingCue
import com.promiseme.core.domain.pose.PoseExerciseType
import com.promiseme.core.domain.pose.PoseFrame
import com.promiseme.core.domain.pose.PoseRepStateMachine
import com.promiseme.core.domain.pose.RepPhase
import com.promiseme.core.domain.usecase.AwardReclaimedPointsUseCase
import com.promiseme.core.domain.usecase.AwardRpRequest
import com.promiseme.core.domain.usecase.AwardRpResult
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class QuickResetStage {
    SETUP,
    ACTIVE_CAMERA,
    CELEBRATION
}

@Immutable
data class QuickResetUiState(
    val stage: QuickResetStage = QuickResetStage.SETUP,
    val exerciseType: PoseExerciseType = PoseExerciseType.JUMPING_JACK,
    val repCount: Int = 0,
    val targetReps: Int = PoseExerciseType.JUMPING_JACK.targetReps,
    val phase: RepPhase = RepPhase.READY,
    val currentAngleDeg: Int? = null,
    val detectedSide: String? = null,
    val coachingCue: PoseCoachingCue = PoseCoachingCue.SEARCHING,
    val latestPoseFrame: PoseFrame? = null,
    val formFeedback: String? = null,
    val useFrontCamera: Boolean = true,
    val isVoiceEnabled: Boolean = true,
    val showDebugHud: Boolean = true,
    val isOffRampBonusActive: Boolean = false,
    val earnedPoints: Int = 0,
    val offRampBonusApplied: Boolean = false,
    val updatedStreak: Int = 0,
    val statusNote: String? = null
)

@HiltViewModel
class QuickResetViewModel @Inject constructor(
    private val awardReclaimedPointsUseCase: AwardReclaimedPointsUseCase,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickResetUiState())
    val uiState: StateFlow<QuickResetUiState> = _uiState.asStateFlow()

    private var stateMachine = PoseRepStateMachine(PoseExerciseType.JUMPING_JACK)
    private var completionSubmitted = false

    init {
        viewModelScope.launch {
            val offRamp = userPreferencesRepository.getOffRampState()
            _uiState.update {
                it.copy(isOffRampBonusActive = offRamp.isActive(timeProvider.nowMillis()))
            }
        }
    }

    fun selectExercise(type: PoseExerciseType) {
        if (_uiState.value.stage != QuickResetStage.SETUP) return
        val reps = _uiState.value.targetReps
        stateMachine = PoseRepStateMachine(type, targetReps = reps)
        _uiState.update {
            it.copy(
                exerciseType = type,
                repCount = 0,
                phase = RepPhase.READY,
                coachingCue = PoseCoachingCue.SEARCHING,
                formFeedback = null
            )
        }
    }

    fun selectTargetReps(reps: Int) {
        if (_uiState.value.stage != QuickResetStage.SETUP) return
        val clamped = reps.coerceIn(5, 30)
        stateMachine = PoseRepStateMachine(_uiState.value.exerciseType, targetReps = clamped)
        _uiState.update {
            it.copy(
                targetReps = clamped,
                repCount = 0
            )
        }
    }

    fun toggleCameraFacing() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera, latestPoseFrame = null) }
    }

    fun toggleVoiceEnabled() {
        _uiState.update { it.copy(isVoiceEnabled = !it.isVoiceEnabled) }
    }

    fun toggleDebugHud() {
        _uiState.update { it.copy(showDebugHud = !it.showDebugHud) }
    }

    fun startCameraSession() {
        completionSubmitted = false
        val type = _uiState.value.exerciseType
        val reps = _uiState.value.targetReps
        stateMachine = PoseRepStateMachine(type, targetReps = reps)
        _uiState.update {
            it.copy(
                stage = QuickResetStage.ACTIVE_CAMERA,
                repCount = 0,
                phase = RepPhase.READY,
                currentAngleDeg = null,
                detectedSide = null,
                coachingCue = PoseCoachingCue.SEARCHING,
                latestPoseFrame = null,
                formFeedback = "Face the camera or turn sideways — watch the green skeleton!",
                statusNote = null
            )
        }
    }

    fun stopCameraSession() {
        _uiState.update {
            it.copy(
                stage = QuickResetStage.SETUP,
                latestPoseFrame = null,
                formFeedback = null
            )
        }
    }

    fun onPoseFrame(frame: PoseFrame) {
        if (_uiState.value.stage != QuickResetStage.ACTIVE_CAMERA || completionSubmitted) return
        val next = stateMachine.evaluateFrame(frame)
        _uiState.update {
            it.copy(
                repCount = next.repCount,
                phase = next.phase,
                currentAngleDeg = next.currentAngleDeg?.toInt(),
                detectedSide = next.detectedSide,
                coachingCue = next.coachingCue,
                latestPoseFrame = frame,
                formFeedback = next.formFeedback
            )
        }
        if (next.isCompleted && !completionSubmitted) {
            completionSubmitted = true
            submitCompletedReset()
        }
    }

    fun onNoPoseDetected() {
        if (_uiState.value.stage != QuickResetStage.ACTIVE_CAMERA) return
        _uiState.update {
            it.copy(
                latestPoseFrame = null,
                currentAngleDeg = null,
                detectedSide = null,
                coachingCue = PoseCoachingCue.SEARCHING,
                formFeedback = "No body detected yet — step back slightly into good light."
            )
        }
    }

    fun onAnalyzerError(message: String) {
        _uiState.update { it.copy(statusNote = message) }
    }

    private fun submitCompletedReset() {
        viewModelScope.launch {
            val result = awardReclaimedPointsUseCase(
                AwardRpRequest(
                    habitType = HabitType.QUICK_RESET,
                    durationMins = 2
                )
            )
            when (result) {
                is AwardRpResult.Awarded -> {
                    _uiState.update {
                        it.copy(
                            stage = QuickResetStage.CELEBRATION,
                            earnedPoints = result.proofLog.pointsEarned,
                            offRampBonusApplied = result.proofLog.offRampBonus,
                            updatedStreak = result.streakUpdate.streakState.currentStreak,
                            statusNote = result.streakUpdate.empathyMessage
                                ?: "${it.targetReps} ${it.exerciseType.displayName.lowercase()} verified on-device!"
                        )
                    }
                }
                is AwardRpResult.DailyLimitReached -> {
                    _uiState.update {
                        it.copy(
                            stage = QuickResetStage.CELEBRATION,
                            earnedPoints = 0,
                            statusNote = "Awesome extra set! You already claimed today's Quick Reset bonus (${result.dailyLimit}x/day)."
                        )
                    }
                }
                is AwardRpResult.ThresholdNotMet,
                AwardRpResult.DuplicateRecord -> {
                    _uiState.update { it.copy(stage = QuickResetStage.CELEBRATION) }
                }
            }
        }
    }
}
