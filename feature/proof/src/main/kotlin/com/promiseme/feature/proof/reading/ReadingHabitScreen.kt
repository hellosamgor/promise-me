package com.promiseme.feature.proof.reading

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PhoneLocked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.promiseme.core.designsystem.component.MetricPillBadge
import com.promiseme.core.designsystem.component.PromisePrimaryButton
import com.promiseme.core.designsystem.component.PromiseSecondaryButton
import com.promiseme.core.designsystem.component.TactileCard
import com.promiseme.core.designsystem.theme.PromiseMeNumericStyles
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens

@Composable
fun ReadingHabitRoute(
    onBackToDashboard: () -> Unit,
    viewModel: ReadingHabitViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onHostStopped(powerManager.isInteractive)
                Lifecycle.Event.ON_RESUME -> viewModel.onHostResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ReadingHabitScreen(
        uiState = uiState,
        takeawayState = viewModel.takeawayTextFieldState,
        onSelectDuration = viewModel::selectDuration,
        onStartTimer = viewModel::startFocusTimer,
        onResumeTimer = viewModel::resumeFocusTimer,
        onSubmitTakeaway = viewModel::submitTakeaway,
        onBackToDashboard = onBackToDashboard
    )
}

@Composable
fun ReadingHabitScreen(
    uiState: ReadingUiState,
    takeawayState: TextFieldState,
    onSelectDuration: (Int) -> Unit,
    onStartTimer: () -> Unit,
    onResumeTimer: () -> Unit,
    onSubmitTakeaway: () -> Unit,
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
                    text = "Focused Reading",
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.isOffRampBonusActive && uiState.stage != ReadingStage.CELEBRATION) {
                MetricPillBadge(
                    text = "+15 RP Off-Ramp Bonus Active",
                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                )
            }

            when (uiState.stage) {
                ReadingStage.SETUP -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Lock your phone & read",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Start the timer, turn off your screen, and dive into a book or article. Switching to another app for more than 15 seconds pauses the clock.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = uiState.targetDurationMins == 15,
                                    onClick = { onSelectDuration(15) },
                                    label = { Text("15 min (30 RP)") }
                                )
                                FilterChip(
                                    selected = uiState.targetDurationMins == 30,
                                    onClick = { onSelectDuration(30) },
                                    label = { Text("30 min (40 RP)") }
                                )
                            }
                        }
                    }

                    PromisePrimaryButton(
                        text = "Start ${uiState.targetDurationMins}-Min Reading Timer",
                        onClick = onStartTimer,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.mintSuccess
                    )
                }

                ReadingStage.FOCUSING -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneLocked,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = uiState.formattedRemaining,
                                style = PromiseMeNumericStyles.TimerDisplay,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            LinearProgressIndicator(
                                progress = { uiState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = PromiseMeThemeTokens.colors.mintSuccess,
                                trackColor = PromiseMeThemeTokens.colors.subtleDivider
                            )
                            Text(
                                text = "You can lock your screen now — your reading timer keeps running in the background.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                        }
                    }
                }

                ReadingStage.PAUSED_LEFT_APP -> {
                    TactileCard(
                        containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PauseCircle,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.calmIndigo,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = uiState.formattedRemaining,
                                style = PromiseMeNumericStyles.TimerDisplay
                            )
                            Text(
                                text = uiState.statusNote
                                    ?: "Paused while you stepped away — ready to pick back up?",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    PromisePrimaryButton(
                        text = "Resume Reading",
                        onClick = onResumeTimer,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.mintSuccess
                    )
                    PromiseSecondaryButton(
                        text = "Back to Dashboard",
                        onClick = onBackToDashboard,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ReadingStage.TAKEAWAY -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Time's up! One quick takeaway",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "Write one sentence about what you just read to verify your session and bank your Reclaimed Points.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                            OutlinedTextField(
                                state = takeawayState,
                                modifier = Modifier.fillMaxWidth(),
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 5),
                                shape = RoundedCornerShape(16.dp),
                                placeholder = { Text("What stood out to you in this reading session?") }
                            )
                            uiState.statusNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PromiseMeThemeTokens.colors.calmIndigo
                                )
                            }
                        }
                    }

                    PromisePrimaryButton(
                        text = "Verify & Claim RP",
                        onClick = onSubmitTakeaway,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.mintSuccess
                    )
                }

                ReadingStage.CELEBRATION -> {
                    TactileCard(
                        containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Celebration,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (uiState.earnedPoints > 0) {
                                    "+${uiState.earnedPoints} RP Reclaimed!"
                                } else {
                                    "Reading Logged!"
                                },
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.offRampBonusApplied) {
                                MetricPillBadge(
                                    text = "Includes +15 RP Off-Ramp Bonus",
                                    containerColor = PromiseMeThemeTokens.colors.cardSurface,
                                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                                )
                            }
                            if (uiState.updatedStreak > 0) {
                                Text(
                                    text = "Current streak: ${uiState.updatedStreak} day(s)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            uiState.statusNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = PromiseMeThemeTokens.colors.secondaryText
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    PromisePrimaryButton(
                        text = "Back to Dashboard",
                        onClick = onBackToDashboard,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
