package com.promiseme.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material3.Switch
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
import com.promiseme.core.model.MonitorLiveStatus
import com.promiseme.core.model.StreakState

@Composable
fun DashboardRoute(
    openOffRampChooser: Boolean = false,
    onDismissOffRampChooser: () -> Unit = {},
    onStartReading: () -> Unit,
    onStartExerciseSync: () -> Unit,
    onStartQuickReset: () -> Unit,
    onStartBreathe: () -> Unit,
    onOpenStats: () -> Unit,
    onEditPact: () -> Unit,
    onEnsureMonitorRunning: () -> Unit,
    onStopMonitor: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DashboardScreen(
        uiState = uiState,
        openOffRampChooser = openOffRampChooser,
        onDismissOffRampChooser = onDismissOffRampChooser,
        onStartReading = onStartReading,
        onStartExerciseSync = onStartExerciseSync,
        onStartQuickReset = onStartQuickReset,
        onStartBreathe = onStartBreathe,
        onOpenStats = onOpenStats,
        onEditPact = onEditPact,
        onActivatePanicShield = { mins ->
            viewModel.activatePanicShield(mins)
            onEnsureMonitorRunning()
        },
        onDeactivatePanicShield = viewModel::deactivatePanicShield,
        onToggleDarkMode = viewModel::toggleDarkMode,
        onDismissEmpathyBanner = viewModel::dismissEmpathyBanner,
        onEnsureMonitorRunning = onEnsureMonitorRunning,
        onStopMonitor = onStopMonitor
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    openOffRampChooser: Boolean = false,
    onDismissOffRampChooser: () -> Unit = {},
    onStartReading: () -> Unit,
    onStartExerciseSync: () -> Unit,
    onStartQuickReset: () -> Unit,
    onStartBreathe: () -> Unit,
    onOpenStats: () -> Unit,
    onEditPact: () -> Unit,
    onActivatePanicShield: (Int) -> Unit,
    onDeactivatePanicShield: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onDismissEmpathyBanner: () -> Unit,
    onEnsureMonitorRunning: () -> Unit,
    onStopMonitor: () -> Unit
) {
    var showPanicSheet by remember { mutableStateOf(false) }
    var showRpGuideSheet by remember { mutableStateOf(false) }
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
                Row {
                    IconButton(onClick = onOpenStats) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "View reclaimed time stats",
                            tint = MaterialTheme.colorScheme.onBackground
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
                                text = "Off-Ramp Bonus Ready (+5 min)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Nice catch! Finish any habit below within 20 minutes to bank +5 bonus minutes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                        }
                    }
                }
            }

            // Live Guard Activation & Remaining View Time Card
            GuardStatusCard(
                status = uiState.monitorStatus,
                watchedAppCount = uiState.monitoredApps.size,
                configuredLimitMins = uiState.monitoredApps.firstOrNull()?.maxSessionMins ?: 15,
                onStartGuard = onEnsureMonitorRunning,
                onStopGuard = onStopMonitor
            )

            // Streak + Minute Bank + Daily Goal Hero Card
            StreakAndRpCard(
                streakState = uiState.streakState,
                bankedMinutes = uiState.bankedMinutes,
                todayEarnedMins = uiState.todayRp,
                dailyGoalMins = uiState.dailyRpGoal,
                onOpenRpGuide = { showRpGuideSheet = true }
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
                icon = Icons.Rounded.FitnessCenter,
                accentColor = PromiseMeThemeTokens.colors.amberStreak,
                accentContainer = PromiseMeThemeTokens.colors.amberStreakContainer,
                title = "1-Min Sweat Burst",
                subtitle = "Jumping jacks, push-ups, or squats (on-device camera)",
                rpLabel = if (uiState.isOffRampBonusActive) "+15 min" else "+10 min",
                onClick = onStartQuickReset
            )

            HabitQuickStartCard(
                icon = Icons.Rounded.Air,
                accentColor = PromiseMeThemeTokens.colors.calmIndigo,
                accentContainer = PromiseMeThemeTokens.colors.calmIndigoContainer,
                title = "1-Min Breathe & Hydrate",
                subtitle = "60-sec calm box-breathing + water break (great late at night)",
                rpLabel = if (uiState.isOffRampBonusActive) "+15 min" else "+10 min",
                onClick = onStartBreathe
            )

            HabitQuickStartCard(
                icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                accentColor = MaterialTheme.colorScheme.primary,
                accentContainer = MaterialTheme.colorScheme.primaryContainer,
                title = "15-Min Walk / Workout",
                subtitle = "Live pocket step counter or Health Connect sync",
                rpLabel = if (uiState.isOffRampBonusActive) "+20 min" else "+15 min",
                onClick = onStartExerciseSync
            )

            HabitQuickStartCard(
                icon = Icons.Rounded.AutoStories,
                accentColor = PromiseMeThemeTokens.colors.mintSuccess,
                accentContainer = PromiseMeThemeTokens.colors.mintSuccessContainer,
                title = "15-Min Focused Reading",
                subtitle = "Screen-off reading timer + 1-sentence takeaway",
                rpLabel = if (uiState.isOffRampBonusActive) "+20 min" else "+15 min",
                onClick = onStartReading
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

            // Personal Pact Card (clean — Guard controls now live in GuardStatusCard at top)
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

    if (openOffRampChooser) {
        ModalBottomSheet(onDismissRequest = onDismissOffRampChooser) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose Your Off-Ramp",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Nice catch! Pick how you want to reset right now — your next completed habit gets +5 bonus minutes banked.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
                PromisePrimaryButton(
                    text = "1-Min Sweat Burst (+15 min)",
                    onClick = onStartQuickReset,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = PromiseMeThemeTokens.colors.mintSuccess
                )
                PromisePrimaryButton(
                    text = "1-Min Breathe & Hydrate (+15 min)",
                    onClick = onStartBreathe,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = PromiseMeThemeTokens.colors.calmIndigo
                )
                PromiseSecondaryButton(
                    text = "15-Min Walk / Workout (+20 min)",
                    onClick = onStartExerciseSync,
                    modifier = Modifier.fillMaxWidth()
                )
                PromiseSecondaryButton(
                    text = "15-Min Focused Reading (+20 min)",
                    onClick = onStartReading,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showRpGuideSheet) {
        ModalBottomSheet(onDismissRequest = { showRpGuideSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "How Your Minute Bank Works",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "1. Do a habit → Earn +10 to +30 min into your bank.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "2. Hit a scroll limit? → Spend banked minutes for guilt-free extra time, or take an Off-Ramp for +5 bonus min.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "3. Keep your streak → Any 1 habit/day extends your streak. Every 5 days earns a free Rest Pass.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                PromisePrimaryButton(
                    text = "Got It",
                    onClick = { showRpGuideSheet = false },
                    modifier = Modifier.fillMaxWidth()
                )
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
private fun GuardStatusCard(
    status: MonitorLiveStatus,
    watchedAppCount: Int,
    configuredLimitMins: Int,
    onStartGuard: () -> Unit,
    onStopGuard: () -> Unit
) {
    val isRunning = status.isRunning
    val limitSec = if (isRunning) status.limitSeconds.coerceAtLeast(60) else configuredLimitMins * 60
    val snoozeRem = status.snoozeRemainingSeconds
    val viewRem = status.remainingViewSeconds
    val remainingSec: Int = when {
        !isRunning -> limitSec
        snoozeRem != null -> snoozeRem
        viewRem != null -> viewRem
        else -> limitSec
    }
    val remainingLabel = formatMinSec(remainingSec)
    val scopeLabel = if (status.isSharedPool) "Shared Pool" else "Per-App"

    TactileCard(
        containerColor = if (isRunning) {
            PromiseMeThemeTokens.colors.mintSuccessContainer
        } else {
            PromiseMeThemeTokens.colors.cardSurface
        },
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRunning) {
                                PromiseMeThemeTokens.colors.mintSuccess
                            } else {
                                PromiseMeThemeTokens.colors.secondaryText
                            }
                        )
                )
                Column {
                    Text(
                        text = if (isRunning) "Guard Active" else "Guard Paused",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isRunning) {
                            "Watching $watchedAppCount app(s) • $scopeLabel"
                        } else {
                            "Turn on to watch $watchedAppCount app(s) in the background"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                }
            }
            Switch(
                checked = isRunning,
                onCheckedChange = { enabled ->
                    if (enabled) onStartGuard() else onStopGuard()
                }
            )
        }

        if (isRunning) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (status.snoozeRemainingSeconds != null) {
                        "Extra time left"
                    } else {
                        "View time left today"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = remainingLabel,
                    style = PromiseMeNumericStyles.MetricBadge,
                    color = PromiseMeThemeTokens.colors.mintSuccess
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (remainingSec.toFloat() / limitSec.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = PromiseMeThemeTokens.colors.mintSuccess,
                trackColor = PromiseMeThemeTokens.colors.cardSurface
            )
        }
    }
}

private fun formatMinSec(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return when {
        mins > 0 && secs > 0 -> "${mins}m ${secs}s"
        mins > 0 -> "${mins}m 00s"
        else -> "${secs}s"
    }
}

@Composable
private fun StreakAndRpCard(
    streakState: StreakState,
    bankedMinutes: Int,
    todayEarnedMins: Int,
    dailyGoalMins: Int,
    onOpenRpGuide: () -> Unit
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
                        text = "Minute Bank: $bankedMinutes min available",
                        style = MaterialTheme.typography.bodySmall,
                        color = PromiseMeThemeTokens.colors.mintSuccess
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Today's Earned Minutes",
                    style = MaterialTheme.typography.labelLarge
                )
                IconButton(
                    onClick = onOpenRpGuide,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "How Minute Bank works",
                        tint = PromiseMeThemeTokens.colors.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = "$todayEarnedMins / $dailyGoalMins min",
                style = PromiseMeNumericStyles.MetricBadge,
                color = PromiseMeThemeTokens.colors.mintSuccess
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { (todayEarnedMins.toFloat() / dailyGoalMins.toFloat()).coerceIn(0f, 1f) },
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
