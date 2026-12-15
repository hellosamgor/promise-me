package com.promiseme.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.promiseme.core.designsystem.component.MetricPillBadge
import com.promiseme.core.designsystem.component.TactileCard
import com.promiseme.core.designsystem.theme.PromiseMeNumericStyles
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens
import com.promiseme.core.domain.usecase.DailyRpStat
import com.promiseme.core.model.HabitType

@Composable
fun StatsRoute(
    onBackToDashboard: () -> Unit,
    viewModel: StatsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StatsScreen(
        uiState = uiState,
        onBackToDashboard = onBackToDashboard
    )
}

@Composable
fun StatsScreen(
    uiState: StatsUiState,
    onBackToDashboard: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackToDashboard) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to dashboard"
                    )
                }
                Text(
                    text = "Reclaimed Time",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Weekly Summary
            TactileCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "LAST 7 DAYS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PromiseMeThemeTokens.colors.secondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${uiState.weeklyTotalRp} min",
                            style = PromiseMeNumericStyles.MetricLarge,
                            color = PromiseMeThemeTokens.colors.mintSuccess
                        )
                        Text(
                            text = "${uiState.weeklyReclaimedMins} focused minutes logged",
                            style = MaterialTheme.typography.bodySmall,
                            color = PromiseMeThemeTokens.colors.secondaryText
                        )
                    }
                    MetricPillBadge(
                        text = "${uiState.offRampsTakenCount} Off-Ramps",
                        containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                        contentColor = PromiseMeThemeTokens.colors.calmIndigo
                    )
                }
            }

            // 7-Day Bar Chart
            TactileCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "7-Day Earned Minutes",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (uiState.weeklyTotalRp == 0) {
                    Text(
                        text = "Your reclaimed minutes will show up here after your first off-ramp. Zero pressure — every small win counts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                } else {
                    WeeklyBarChart(dailyStats = uiState.dailyStats)
                }
            }

            // Habit Breakdown Card
            TactileCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Weekly Habit Breakdown",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HabitCountRow("Focused Reading", uiState.habitCounts[HabitType.READ] ?: 0)
                    HabitCountRow("Exercise Sync / Movement", uiState.habitCounts[HabitType.MOVE] ?: 0)
                    HabitCountRow("Quick Physical Reset", uiState.habitCounts[HabitType.QUICK_RESET] ?: 0)
                    HabitCountRow("Check-Ins Surfaced", uiState.spiralsInterceptedCount)
                }
            }
        }
    }
}

@Composable
private fun WeeklyBarChart(dailyStats: List<DailyRpStat>) {
    val maxRp = (dailyStats.maxOfOrNull { it.totalRp } ?: 60).coerceAtLeast(30)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        dailyStats.forEach { day ->
            val fraction = (day.totalRp.toFloat() / maxRp.toFloat()).coerceIn(0f, 1f)
            val barHeight = (104f * fraction).dp.coerceAtLeast(8.dp)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                if (day.totalRp > 0) {
                    Text(
                        text = "${day.totalRp}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(
                            if (day.totalRp > 0) {
                                PromiseMeThemeTokens.colors.mintSuccess
                            } else {
                                PromiseMeThemeTokens.colors.subtleDivider
                            }
                        )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = day.dayShortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
            }
        }
    }
}

@Composable
private fun HabitCountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "$count",
            style = PromiseMeNumericStyles.MetricBadge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
