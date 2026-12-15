package com.promiseme.feature.proof.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.health.connect.client.PermissionController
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
fun ExerciseSyncRoute(
    onBackToDashboard: () -> Unit,
    viewModel: ExerciseSyncViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        viewModel.onPermissionsResult(granted)
    }

    val activityRecognitionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Start workout regardless of grant (gracefully falls back to time-only if denied)
        viewModel.startFallbackWorkout()
    }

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

    // Hardware pedometer (Sensor.TYPE_STEP_COUNTER) for live pocket step tracking (near-zero battery)
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        viewModel.setStepSensorAvailable(stepSensor != null)
        val listener = if (stepSensor != null) {
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val value = event?.values?.firstOrNull() ?: return
                    viewModel.onRawStepCounterEvent(value)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        } else {
            null
        }
        if (stepSensor != null && listener != null) {
            runCatching {
                sensorManager.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        onDispose {
            if (listener != null) {
                runCatching { sensorManager?.unregisterListener(listener) }
            }
        }
    }

    ExerciseSyncScreen(
        uiState = uiState,
        onRequestHealthPermission = {
            permissionLauncher.launch(viewModel.requiredPermissions)
        },
        onSyncNow = viewModel::syncHealthConnectSessions,
        onSelectFallbackDuration = viewModel::selectFallbackDuration,
        onStartFallback = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            } else {
                viewModel.startFallbackWorkout()
            }
        },
        onResumeFallback = viewModel::resumeFallbackWorkout,
        onCancelFallback = viewModel::cancelFallbackWorkout,
        onBackToDashboard = onBackToDashboard
    )
}

@Composable
fun ExerciseSyncScreen(
    uiState: ExerciseSyncUiState,
    onRequestHealthPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onSelectFallbackDuration: (Int) -> Unit,
    onStartFallback: () -> Unit,
    onResumeFallback: () -> Unit,
    onCancelFallback: () -> Unit,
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
                    text = "Walk / Workout",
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.isOffRampBonusActive && uiState.stage != ExerciseStage.CELEBRATION) {
                MetricPillBadge(
                    text = "+5 min Off-Ramp Bonus Active",
                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                )
            }

            when (uiState.stage) {
                ExerciseStage.READY -> {
                    // Card 1: Health Connect Sync
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "Health Connect",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            when (uiState.availability) {
                                HealthConnectAvailability.AVAILABLE -> {
                                    Text(
                                        text = "Sync any 15+ min workout from your fitness app or watch (+15 min for 15m, +30 min for 30m+).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PromiseMeThemeTokens.colors.secondaryText
                                    )
                                    if (uiState.hasHealthPermission) {
                                        PromisePrimaryButton(
                                            text = if (uiState.isSyncing) "Checking Today's Workouts..." else "Sync Today's Workout",
                                            onClick = onSyncNow,
                                            enabled = !uiState.isSyncing,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        PromisePrimaryButton(
                                            text = "Connect Health Connect",
                                            onClick = onRequestHealthPermission,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED,
                                HealthConnectAvailability.UNAVAILABLE -> {
                                    Text(
                                        text = "Health Connect isn't installed on this device — no worries! Use the built-in Movement Timer below to log your walk, run, or workout.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PromiseMeThemeTokens.colors.secondaryText
                                    )
                                }
                            }
                        }
                    }

                    // Card 2: Built-In Screen-Off Movement Timer (elapsedRealtime)
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "On-Device Movement Timer",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Start the timer, lock your phone, and go for a walk, run, or stretch. Keeps accurate time in your pocket.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = uiState.targetDurationMins == 15,
                                    onClick = { onSelectFallbackDuration(15) },
                                    label = { Text("15 min") }
                                )
                                FilterChip(
                                    selected = uiState.targetDurationMins == 30,
                                    onClick = { onSelectFallbackDuration(30) },
                                    label = { Text("30 min") }
                                )
                            }
                            PromisePrimaryButton(
                                text = "Start ${uiState.targetDurationMins}-Min Movement",
                                onClick = onStartFallback,
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = PromiseMeThemeTokens.colors.mintSuccess
                            )
                        }
                    }

                    uiState.statusNote?.let { note ->
                        TactileCard(
                            containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                ExerciseStage.FALLBACK_RUNNING -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = uiState.formattedRemaining,
                                style = PromiseMeNumericStyles.TimerDisplay,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (uiState.hasStepSensor) {
                                MetricPillBadge(
                                    text = "${uiState.sessionSteps} steps",
                                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                                )
                            }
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
                                text = "You can lock your screen and put your phone in your pocket — we'll bank your RP when the clock hits zero.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                        }
                    }
                    PromiseSecondaryButton(
                        text = "Pause & Return",
                        onClick = onCancelFallback,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ExerciseStage.FALLBACK_PAUSED_LEFT_APP -> {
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
                                    ?: "Paused while you switched apps — lock your screen in your pocket to keep moving!",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    PromisePrimaryButton(
                        text = "Resume Movement",
                        onClick = onResumeFallback,
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = PromiseMeThemeTokens.colors.mintSuccess
                    )
                    PromiseSecondaryButton(
                        text = "End Session",
                        onClick = onCancelFallback,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ExerciseStage.CELEBRATION -> {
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
                                    "+${uiState.earnedPoints} min Banked!"
                                } else {
                                    "Movement Logged!"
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
