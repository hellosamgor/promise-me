package com.promiseme.feature.onboarding

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promiseme.core.model.DefaultTargetApps
import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.PersonalPact
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.PactRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OnboardingStep {
    WELCOME_AGE_GATE,
    SELECT_APPS,
    PERMISSIONS,
    NOTE_TO_FUTURE_ME
}

@Immutable
data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME_AGE_GATE,
    val isAge13PlusConfirmed: Boolean = false,
    val availableApps: List<MonitoredApp> = DefaultTargetApps.presets,
    val selectedPackages: Set<String> = setOf(
        "com.zhiliaoapp.musically",
        "com.instagram.android",
        "com.google.android.youtube"
    ),
    val maxSessionMins: Int = 15,
    val maxOpensPer20m: Int = 4,
    val isSharedLimitEnabled: Boolean = true,
    val hasUsagePermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isSaving: Boolean = false,
    val isCompleted: Boolean = false
) {
    val maxSelectableApps: Int get() = DefaultTargetApps.GUEST_MAX_MONITORED_APPS
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val monitorRepository: MonitorRepository,
    private val pactRepository: PactRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    /**
     * Modern Compose state-based TextFieldState for the "Note to Future Me" self-pact.
     */
    val noteTextFieldState = TextFieldState(
        initialText = "Hey future me — take a breath. You wanted to read and feel clear-headed today."
    )

    init {
        viewModelScope.launch {
            val savedApps = monitorRepository.getMonitoredApps()
            val savedPact = pactRepository.getPersonalPact()
            val sharedLimit = userPreferencesRepository.getSharedLimitEnabled()
            if (savedApps.isNotEmpty()) {
                val first = savedApps.first()
                _uiState.update {
                    it.copy(
                        isAge13PlusConfirmed = true,
                        selectedPackages = savedApps.map { app -> app.packageName }.toSet(),
                        maxSessionMins = first.maxSessionMins,
                        maxOpensPer20m = first.maxOpensPer20m,
                        isSharedLimitEnabled = sharedLimit
                    )
                }
            } else {
                _uiState.update { it.copy(isSharedLimitEnabled = sharedLimit) }
            }
            if (savedPact != null && savedPact.noteText.isNotBlank()) {
                noteTextFieldState.edit {
                    replace(0, length, savedPact.noteText)
                }
            }
        }
    }

    fun setMaxSessionMins(mins: Int) {
        _uiState.update { it.copy(maxSessionMins = mins.coerceAtLeast(1)) }
    }

    fun setMaxOpensPer20m(opens: Int) {
        _uiState.update { it.copy(maxOpensPer20m = opens.coerceAtLeast(0)) }
    }

    fun setSharedLimitEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isSharedLimitEnabled = enabled) }
    }

    fun setAgeConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(isAge13PlusConfirmed = confirmed) }
    }

    fun toggleAppSelection(packageName: String) {
        _uiState.update { state ->
            val current = state.selectedPackages
            val updated = when {
                packageName in current -> current - packageName
                current.size < state.maxSelectableApps -> current + packageName
                else -> current
            }
            state.copy(selectedPackages = updated)
        }
    }

    fun refreshPermissions(hasUsage: Boolean, hasOverlay: Boolean) {
        _uiState.update {
            it.copy(
                hasUsagePermission = hasUsage,
                hasOverlayPermission = hasOverlay
            )
        }
    }

    fun applyNoteSuggestion(suggestion: String) {
        noteTextFieldState.edit {
            replace(0, length, suggestion)
        }
    }

    fun nextStep() {
        _uiState.update { state ->
            val next = when (state.step) {
                OnboardingStep.WELCOME_AGE_GATE -> OnboardingStep.SELECT_APPS
                OnboardingStep.SELECT_APPS -> OnboardingStep.PERMISSIONS
                OnboardingStep.PERMISSIONS -> OnboardingStep.NOTE_TO_FUTURE_ME
                OnboardingStep.NOTE_TO_FUTURE_ME -> OnboardingStep.NOTE_TO_FUTURE_ME
            }
            state.copy(step = next)
        }
    }

    fun previousStep() {
        _uiState.update { state ->
            val prev = when (state.step) {
                OnboardingStep.WELCOME_AGE_GATE -> OnboardingStep.WELCOME_AGE_GATE
                OnboardingStep.SELECT_APPS -> OnboardingStep.WELCOME_AGE_GATE
                OnboardingStep.PERMISSIONS -> OnboardingStep.SELECT_APPS
                OnboardingStep.NOTE_TO_FUTURE_ME -> OnboardingStep.PERMISSIONS
            }
            state.copy(step = prev)
        }
    }

    fun completeOnboarding() {
        val state = _uiState.value
        if (state.isSaving) return
        val noteText = noteTextFieldState.text.toString().trim().ifEmpty {
            "Nice catch. Step away for 15 minutes and do something that makes you feel good."
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val chosenApps = state.availableApps
                .filter { it.packageName in state.selectedPackages }
                .take(state.maxSelectableApps)
                .map { app ->
                    app.copy(
                        maxSessionMins = state.maxSessionMins,
                        maxOpensPer20m = state.maxOpensPer20m
                    )
                }

            monitorRepository.saveMonitoredApps(chosenApps)
            userPreferencesRepository.setSharedLimitEnabled(state.isSharedLimitEnabled)
            pactRepository.savePersonalPact(
                PersonalPact(
                    id = 1,
                    noteText = noteText,
                    voiceMemoPath = null,
                    updatedAt = timeProvider.nowMillis()
                )
            )
            userPreferencesRepository.setAgeVerified(true)
            userPreferencesRepository.setOnboardingCompleted(true)
            _uiState.update { it.copy(isSaving = false, isCompleted = true) }
        }
    }
}
