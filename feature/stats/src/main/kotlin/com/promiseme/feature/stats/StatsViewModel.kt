package com.promiseme.feature.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promiseme.core.domain.usecase.ComputeWeeklyStatsUseCase
import com.promiseme.core.domain.usecase.DailyRpStat
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@Immutable
data class StatsUiState(
    val dailyStats: List<DailyRpStat> = emptyList(),
    val weeklyTotalRp: Int = 0,
    val weeklyReclaimedMins: Int = 0,
    val habitCounts: Map<HabitType, Int> = emptyMap(),
    val spiralsInterceptedCount: Int = 0,
    val offRampsTakenCount: Int = 0
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    habitRepository: HabitRepository,
    monitorRepository: MonitorRepository,
    private val computeWeeklyStatsUseCase: ComputeWeeklyStatsUseCase,
    private val timeProvider: TimeProvider
) : ViewModel() {

    val uiState: StateFlow<StatsUiState> = combine(
        habitRepository.observeProofLogs(),
        monitorRepository.observeRecentSpiralEvents(limit = 200)
    ) { proofLogs, spiralEvents ->
        val summary = computeWeeklyStatsUseCase(
            proofLogs = proofLogs,
            spiralEvents = spiralEvents,
            today = timeProvider.today()
        )
        StatsUiState(
            dailyStats = summary.dailyStats,
            weeklyTotalRp = summary.weeklyTotalRp,
            weeklyReclaimedMins = summary.weeklyReclaimedMins,
            habitCounts = summary.habitCounts,
            spiralsInterceptedCount = summary.spiralsInterceptedCount,
            offRampsTakenCount = summary.offRampsTakenCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatsUiState()
    )
}
