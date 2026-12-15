package com.promiseme.feature.proof.breathe

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
fun BreatheHydrateRoute(
    onBackToDashboard: () -> Unit,
    viewModel: BreatheHydrateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                viewModel.onHostStopped(powerManager.isInteractive)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.phase, uiState.stage) {
        if (uiState.stage == BreatheStage.BREATHING) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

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
                    text = "1-Min Breathe & Hydrate",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.isOffRampBonusActive && uiState.stage != BreatheStage.CELEBRATION) {
                MetricPillBadge(
                    text = "+5 min Off-Ramp Bonus Active",
                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                )
            }

            when (uiState.stage) {
                BreatheStage.READY -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Air,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.calmIndigo,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "60-Second Calm Reset",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Follow the 4-4-4-4 box-breathing orb for 1 minute, look away from the screen, and grab a sip of water. Great for late nights!",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                        }
                    }

                    PromisePrimaryButton(
                        text = "Start 1-Min Breathing",
                        onClick = viewModel::startSession,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.calmIndigo
                    )
                }

                BreatheStage.BREATHING -> {
                    val scale by animateFloatAsState(
                        targetValue = uiState.phase.targetScale,
                        animationSpec = tween(durationMillis = 3_600),
                        label = "breathOrbScale"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .background(PromiseMeThemeTokens.colors.calmIndigoContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = uiState.phase.label,
                                style = MaterialTheme.typography.headlineSmall,
                                color = PromiseMeThemeTokens.colors.calmIndigo
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.formattedRemaining,
                                style = PromiseMeNumericStyles.MetricLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Relax your shoulders and breathe slowly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                    PromiseSecondaryButton(
                        text = "Cancel",
                        onClick = viewModel::cancelSession,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                BreatheStage.PAUSED_LEFT_APP -> {
                    TactileCard(
                        containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PauseCircle,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.calmIndigo,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = uiState.formattedRemaining,
                                style = PromiseMeNumericStyles.MetricLarge
                            )
                            Text(
                                text = uiState.statusNote
                                    ?: "Paused while you switched apps — ready to resume?",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    PromisePrimaryButton(
                        text = "Resume Breathing",
                        onClick = viewModel::resumeSession,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.calmIndigo
                    )
                    PromiseSecondaryButton(
                        text = "Cancel",
                        onClick = viewModel::cancelSession,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                BreatheStage.CELEBRATION -> {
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
                                text = if (uiState.earnedMinutes > 0) {
                                    "+${uiState.earnedMinutes} min Banked!"
                                } else {
                                    "Calm Reset Complete!"
                                },
                                style = MaterialTheme.typography.displaySmall
                            )
                            if (uiState.offRampBonusApplied) {
                                MetricPillBadge(
                                    text = "Includes +5 min Off-Ramp Bonus",
                                    containerColor = PromiseMeThemeTokens.colors.cardSurface,
                                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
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
