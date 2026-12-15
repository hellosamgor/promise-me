package com.promiseme.feature.dashboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promiseme.core.domain.usecase.UpdateStreakAndRestPassUseCase
import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.MonitorLiveStatus
import com.promiseme.core.model.MonitorRuntimeState
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.PersonalPact
import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.PactRepository
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

@Immutable
data class DashboardUiState(
    val streakState: StreakState = StreakState(),
    val bankedMinutes: Int = 0,
    val todayRp: Int = 0,
    val dailyRpGoal: Int = 30,
    val todayHabitCount: Int = 0,
    val panicShield: PanicShield = PanicShield(),
    val panicRemainingMins: Int = 0,
    val isPanicActive: Boolean = false,
    val offRampState: OffRampState = OffRampState(),
    val isOffRampBonusActive: Boolean = false,
    val monitoredApps: List<MonitoredApp> = emptyList(),
    val monitorStatus: MonitorLiveStatus = MonitorLiveStatus(),
    val personalPact: PersonalPact? = null,
    val isDarkMode: Boolean = false,
    val empathyBanner: String? = null
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val monitorRepository: MonitorRepository,
    private val pactRepository: PactRepository,
    private val habitRepository: HabitRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val updateStreakAndRestPassUseCase: UpdateStreakAndRestPassUseCase,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val tickerMillis = MutableStateFlow(timeProvider.nowMillis())
    private val empathyBanner = MutableStateFlow<String?>(null)

    private val todayBounds: Pair<Long, Long>
        get() {
            val zone = ZoneId.systemDefault()
            val today = timeProvider.today()
            val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            return start to end
        }

    val uiState: StateFlow<DashboardUiState> = combine(
        combine(
            userPreferencesRepository.streakState,
            habitRepository.observeTodayProofLogs(todayBounds.first, todayBounds.second),
            monitorRepository.observePanicShield(),
            userPreferencesRepository.offRampState,
            userPreferencesRepository.bankedMinutes
        ) { streak, todayLogs, shield, offRamp, banked ->
            CoreMetrics(streak, banked, todayLogs.sumOf { it.pointsEarned }, todayLogs.size, shield, offRamp)
        },
        combine(
            monitorRepository.observeMonitoredApps(),
            pactRepository.observePersonalPact(),
            userPreferencesRepository.isDarkModeEnabled,
            tickerMillis,
            empathyBanner
        ) { apps, pact, darkMode, nowMillis, banner ->
            AuxMetrics(apps, pact, darkMode ?: false, nowMillis, banner)
        },
        MonitorRuntimeState.status
    ) { core, aux, monitorStatus ->
        val panicActive = core.shield.isCurrentlyActive(aux.nowMillis)
        val remainingMins = if (panicActive) {
            ((core.shield.remainingMillis(aux.nowMillis) + 59_999L) / 60_000L).toInt()
        } else {
            0
        }
        DashboardUiState(
            streakState = core.streak,
            bankedMinutes = core.bankedMinutes,
            todayRp = core.todayRp,
            todayHabitCount = core.todayHabitCount,
            panicShield = core.shield,
            panicRemainingMins = remainingMins,
            isPanicActive = panicActive,
            offRampState = core.offRamp,
            isOffRampBonusActive = core.offRamp.isActive(aux.nowMillis),
            monitoredApps = aux.apps,
            monitorStatus = monitorStatus,
            personalPact = aux.pact,
            isDarkMode = aux.isDarkMode,
            empathyBanner = aux.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

    init {
        viewModelScope.launch {
            val rollover = updateStreakAndRestPassUseCase.evaluateDayRollover()
            if (rollover.empathyMessage != null) {
                empathyBanner.value = rollover.empathyMessage
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                tickerMillis.value = timeProvider.nowMillis()
            }
        }
    }

    fun activatePanicShield(durationMins: Int) {
        viewModelScope.launch {
            val now = timeProvider.nowMillis()
            monitorRepository.activatePanicShield(durationMins = durationMins, nowMillis = now)
            tickerMillis.value = now
        }
    }

    fun deactivatePanicShield() {
        viewModelScope.launch {
            monitorRepository.deactivatePanicShield()
            tickerMillis.value = timeProvider.nowMillis()
        }
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            val next = !uiState.value.isDarkMode
            userPreferencesRepository.setDarkModeEnabled(next)
        }
    }

    fun dismissEmpathyBanner() {
        empathyBanner.value = null
    }

    private data class CoreMetrics(
        val streak: StreakState,
        val bankedMinutes: Int,
        val todayRp: Int,
        val todayHabitCount: Int,
        val shield: PanicShield,
        val offRamp: OffRampState
    )

    private data class AuxMetrics(
        val apps: List<MonitoredApp>,
        val pact: PersonalPact?,
        val isDarkMode: Boolean,
        val nowMillis: Long,
        val banner: String?
    )
}
