package com.promiseme.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.promiseme.core.designsystem.component.MetricPillBadge
import com.promiseme.core.designsystem.component.PromisePrimaryButton
import com.promiseme.core.designsystem.component.PromiseSecondaryButton
import com.promiseme.core.designsystem.component.TactileCard
import com.promiseme.core.designsystem.theme.PromiseMeNumericStyles
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens
import com.promiseme.core.model.StreakState

@Composable
fun DashboardRoute(
    onStartReading: () -> Unit,
    onEditPact: () -> Unit,
    onEnsureMonitorRunning: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DashboardScreen(
        uiState = uiState,
        onStartReading = onStartReading,
        onEditPact = onEditPact,
        onActivatePanicShield = { mins ->
            viewModel.activatePanicShield(mins)
            onEnsureMonitorRunning()
        },
        onDeactivatePanicShield = viewModel::deactivatePanicShield,
        onToggleDarkMode = viewModel::toggleDarkMode,
        onDismissEmpathyBanner = viewModel::dismissEmpathyBanner,
        onEnsureMonitorRunning = onEnsureMonitorRunning
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onStartReading: () -> Unit,
    onEditPact: () -> Unit,
    onActivatePanicShield: (Int) -> Unit,
    onDeactivatePanicShield: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onDismissEmpathyBanner: () -> Unit,
    onEnsureMonitorRunning: () -> Unit
) {
    var showPanicSheet by remember { mutableStateOf(false) }
    var upcomingHabitTitle by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Promise-Me",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Guest Mode • 100% On-Device",
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                }
                IconButton(onClick = onToggleDarkMode) {
                    Icon(
                        imageVector = if (uiState.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (uiState.isDarkMode) "Switch to light mode" else "Switch to dark mode",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Empathetic Rest Pass / Rollover notice (Anti-Shame copy)
            uiState.empathyBanner?.let { message ->
                TactileCard(
                    containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissEmpathyBanner) {
                            Text("Got it")
                        }
                    }
                }
            }

            // Active Off-Ramp Bonus Banner
            if (uiState.isOffRampBonusActive) {
                TactileCard(
                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = PromiseMeThemeTokens.colors.mintSuccess
                        )
                        Column {
                            Text(
                                text = "Off-Ramp Bonus Ready (+15 RP)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Nice catch! Finish a reading session within 20 minutes to claim your bonus.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                        }
                    }
                }
            }

            // Streak + Rest Passes + Daily RP Hero Card
            StreakAndRpCard(
                streakState = uiState.streakState,
                todayRp = uiState.todayRp,
                dailyRpGoal = uiState.dailyRpGoal
            )

            // "I'm Stuck" Panic Button Card
            PanicShieldCard(
                isActive = uiState.isPanicActive,
                remainingMins = uiState.panicRemainingMins,
                onOpenSheet = { showPanicSheet = true },
                onEndEarly = onDeactivatePanicShield
            )

            // Quick-Start Real-World Habits
            Text(
                text = "Take an Off-Ramp",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp)
            )

            HabitQuickStartCard(
                icon = Icons.Rounded.AutoStories,
                accentColor = PromiseMeThemeTokens.colors.mintSuccess,
                accentContainer = PromiseMeThemeTokens.colors.mintSuccessContainer,
                title = "Focused Reading",
                subtitle = "15-min screen-off timer + 1-sentence takeaway",
                rpLabel = if (uiState.isOffRampBonusActive) "+45 RP" else "+30 RP",
                onClick = onStartReading
            )

            HabitQuickStartCard(
                icon = Icons.Rounded.DirectionsRun,
                accentColor = MaterialTheme.colorScheme.primary,
                accentContainer = MaterialTheme.colorScheme.primaryContainer,
                title = "Move & Quick Reset",
                subtitle = "Health Connect workouts & 15-rep push-up reset",
                rpLabel = "Phase 2",
                onClick = { upcomingHabitTitle = "Move & Quick Reset" }
            )

            HabitQuickStartCard(
                icon = Icons.Rounded.Groups,
                accentColor = PromiseMeThemeTokens.colors.calmIndigo,
                accentContainer = PromiseMeThemeTokens.colors.calmIndigoContainer,
                title = "Real-World Hangout",
                subtitle = "Live camera check-in with friends & Circle cheers",
                rpLabel = "Phase 3",
                onClick = { upcomingHabitTitle = "Real-World Hangout" }
            )

            // Personal Pact & Guard Status
            TactileCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Note to Future Me",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onEditPact) {
                        Text("Edit Pact")
                    }
                }
                Text(
                    text = uiState.personalPact?.noteText
                        ?: "Take a breath. Put the phone down for 15 minutes and reset.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Watching ${uiState.monitoredApps.size} app(s) • Screen-off friendly",
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                    TextButton(onClick = onEnsureMonitorRunning) {
                        Text("Start Guard")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showPanicSheet) {
        ModalBottomSheet(onDismissRequest = { showPanicSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Need a breather?",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Turn on Panic Shield to surface your Note to Future Me immediately whenever you open one of your watched apps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PromisePrimaryButton(
                        text = "30 Minutes",
                        onClick = {
                            onActivatePanicShield(30)
                            showPanicSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PromiseSecondaryButton(
                        text = "60 Minutes",
                        onClick = {
                            onActivatePanicShield(60)
                            showPanicSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    upcomingHabitTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { upcomingHabitTitle = null },
            title = { Text(title) },
            text = {
                Text(
                    "This verification flow plugs into the same local HabitRepository in the next build phase. Try Focused Reading right now to earn Reclaimed Points and grow your streak!"
                )
            },
            confirmButton = {
                TextButton(onClick = { upcomingHabitTitle = null }) {
                    Text("Sounds good")
                }
            }
        )
    }
}

@Composable
private fun StreakAndRpCard(
    streakState: StreakState,
    todayRp: Int,
    dailyRpGoal: Int
) {
    TactileCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = "Current streak",
                    tint = PromiseMeThemeTokens.colors.amberStreak,
                    modifier = Modifier.size(34.dp)
                )
                Column {
                    Text(
                        text = "${streakState.currentStreak} day streak",
                        style = PromiseMeNumericStyles.MetricLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Total reclaimed: ${streakState.totalReclaimedPoints} RP",
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                }
            }
            MetricPillBadge(
                text = "${streakState.restPassesBanked}/${StreakState.MAX_REST_PASSES} Passes",
                containerColor = PromiseMeThemeTokens.colors.amberStreakContainer,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Today's Reclaimed Points",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = "$todayRp / $dailyRpGoal RP",
                style = PromiseMeNumericStyles.MetricBadge,
                color = PromiseMeThemeTokens.colors.mintSuccess
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (todayRp.toFloat() / dailyRpGoal.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = PromiseMeThemeTokens.colors.mintSuccess,
            trackColor = PromiseMeThemeTokens.colors.subtleDivider
        )
    }
}

@Composable
private fun PanicShieldCard(
    isActive: Boolean,
    remainingMins: Int,
    onOpenSheet: () -> Unit,
    onEndEarly: () -> Unit
) {
    TactileCard(
        containerColor = if (isActive) {
            PromiseMeThemeTokens.colors.calmIndigoContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (isActive) {
                        PromiseMeThemeTokens.colors.calmIndigo
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(30.dp)
                )
                Column {
                    Text(
                        text = if (isActive) "Panic Shield Active" else "I'm Stuck in a Scroll",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isActive) {
                            "$remainingMins min left — watched apps will show your pact immediately."
                        } else {
                            "Shield watched apps for 30 or 60 minutes right now."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (isActive) {
            PromiseSecondaryButton(
                text = "Turn Off Shield",
                onClick = onEndEarly,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            PromisePrimaryButton(
                text = "Activate Panic Shield",
                onClick = onOpenSheet,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun HabitQuickStartCard(
    icon: ImageVector,
    accentColor: Color,
    accentContainer: Color,
    title: String,
    subtitle: String,
    rpLabel: String,
    onClick: () -> Unit
) {
    TactileCard(
        onClick = onClick,
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(32.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
            }
            MetricPillBadge(
                text = rpLabel,
                containerColor = accentContainer,
                contentColor = accentColor
            )
        }
    }
}
