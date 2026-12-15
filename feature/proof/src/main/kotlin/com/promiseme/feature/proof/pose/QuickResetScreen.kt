package com.promiseme.feature.proof.pose

import android.Manifest
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.promiseme.core.designsystem.component.MetricPillBadge
import com.promiseme.core.designsystem.component.PromisePrimaryButton
import com.promiseme.core.designsystem.component.PromiseSecondaryButton
import com.promiseme.core.designsystem.component.TactileCard
import com.promiseme.core.designsystem.theme.PromiseMeNumericStyles
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens
import com.promiseme.core.domain.pose.PoseCoachingCue
import com.promiseme.core.domain.pose.PoseExerciseType
import com.promiseme.core.domain.pose.PoseFrame
import com.promiseme.core.domain.pose.PoseLandmarkPoint
import com.promiseme.core.domain.pose.PoseRepStateMachine
import com.promiseme.core.domain.pose.RepPhase
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun QuickResetRoute(
    onBackToDashboard: () -> Unit,
    viewModel: QuickResetViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.startCameraSession()
        }
    }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.US
                ttsReady = true
            }
        }
        engine
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    // Tactile haptic pulse + voice count on each newly counted rep & on completion
    LaunchedEffect(uiState.repCount) {
        if (uiState.repCount > 0) {
            val done = uiState.repCount >= uiState.targetReps
            haptic.performHapticFeedback(
                if (done) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
            if (uiState.isVoiceEnabled && ttsReady) {
                val spoken = if (done) "${uiState.repCount}. Awesome job!" else "${uiState.repCount}"
                tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "rep_${uiState.repCount}")
            }
        }
    }

    var lastVoiceCueMs by remember { mutableStateOf(0L) }
    var announcedReady by remember { mutableStateOf(false) }

    // Voice-over coaching for positioning & depth (throttled every 4s so it's helpful, never spammy)
    LaunchedEffect(uiState.coachingCue, uiState.stage) {
        if (uiState.stage != QuickResetStage.ACTIVE_CAMERA) {
            announcedReady = false
            return@LaunchedEffect
        }
        if (!uiState.isVoiceEnabled || !ttsReady) return@LaunchedEffect

        val now = android.os.SystemClock.elapsedRealtime()
        when (uiState.coachingCue) {
            PoseCoachingCue.PUSH_UP -> {
                tts.speak("Good! Up!", TextToSpeech.QUEUE_FLUSH, null, "cue_up")
                lastVoiceCueMs = now
            }
            PoseCoachingCue.READY_GO_DOWN -> {
                if (!announcedReady) {
                    announcedReady = true
                    tts.speak("Got you! Start going down.", TextToSpeech.QUEUE_FLUSH, null, "cue_ready")
                    lastVoiceCueMs = now
                }
            }
            PoseCoachingCue.GO_LOWER -> {
                if (now - lastVoiceCueMs > 3_500L) {
                    tts.speak("A little lower", TextToSpeech.QUEUE_FLUSH, null, "cue_lower")
                    lastVoiceCueMs = now
                }
            }
            PoseCoachingCue.SEARCHING -> {
                if (now - lastVoiceCueMs > 5_000L) {
                    tts.speak("Step back a little so I can see you", TextToSpeech.QUEUE_FLUSH, null, "cue_search")
                    lastVoiceCueMs = now
                }
            }
            PoseCoachingCue.REP_COUNTED -> Unit
        }
    }

    QuickResetScreen(
        uiState = uiState,
        hasCameraPermission = hasCameraPermission,
        onSelectExercise = viewModel::selectExercise,
        onSelectTargetReps = viewModel::selectTargetReps,
        onStartClick = {
            if (hasCameraPermission) {
                viewModel.startCameraSession()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        onToggleCamera = viewModel::toggleCameraFacing,
        onToggleVoice = viewModel::toggleVoiceEnabled,
        onToggleDebugHud = viewModel::toggleDebugHud,
        onStopCamera = viewModel::stopCameraSession,
        onPoseFrame = viewModel::onPoseFrame,
        onNoPoseDetected = viewModel::onNoPoseDetected,
        onAnalyzerError = viewModel::onAnalyzerError,
        onBackToDashboard = onBackToDashboard
    )
}

@Composable
fun QuickResetScreen(
    uiState: QuickResetUiState,
    hasCameraPermission: Boolean,
    onSelectExercise: (PoseExerciseType) -> Unit,
    onSelectTargetReps: (Int) -> Unit,
    onStartClick: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleDebugHud: () -> Unit,
    onStopCamera: () -> Unit,
    onPoseFrame: (PoseFrame) -> Unit,
    onNoPoseDetected: () -> Unit,
    onAnalyzerError: (String) -> Unit,
    onBackToDashboard: () -> Unit
) {
    if (uiState.stage == QuickResetStage.ACTIVE_CAMERA) {
        ActivePoseCameraView(
            uiState = uiState,
            onToggleCamera = onToggleCamera,
            onToggleVoice = onToggleVoice,
            onToggleDebugHud = onToggleDebugHud,
            onStopCamera = onStopCamera,
            onPoseFrame = onPoseFrame,
            onNoPoseDetected = onNoPoseDetected,
            onAnalyzerError = onAnalyzerError
        )
        return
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
                    text = "1-Min Sweat Burst",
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
            if (uiState.isOffRampBonusActive && uiState.stage != QuickResetStage.CELEBRATION) {
                MetricPillBadge(
                    text = "+5 min Off-Ramp Bonus Active",
                    containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                    contentColor = PromiseMeThemeTokens.colors.mintSuccess
                )
            }

            when (uiState.stage) {
                QuickResetStage.SETUP -> {
                    TactileCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "${uiState.targetReps} Reps to Bank +10 Min",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Prop your phone up facing you or to your side. Voice cues will guide you and count every rep (+10 min banked, up to 2x/day).",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = PromiseMeThemeTokens.colors.secondaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = uiState.exerciseType == PoseExerciseType.JUMPING_JACK,
                                    onClick = { onSelectExercise(PoseExerciseType.JUMPING_JACK) },
                                    label = { Text("Jacks") }
                                )
                                FilterChip(
                                    selected = uiState.exerciseType == PoseExerciseType.PUSH_UP,
                                    onClick = { onSelectExercise(PoseExerciseType.PUSH_UP) },
                                    label = { Text("Push-Ups") }
                                )
                                FilterChip(
                                    selected = uiState.exerciseType == PoseExerciseType.SQUAT,
                                    onClick = { onSelectExercise(PoseExerciseType.SQUAT) },
                                    label = { Text("Squats") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = uiState.targetReps == 5,
                                    onClick = { onSelectTargetReps(5) },
                                    label = { Text("5 Reps (Test)") }
                                )
                                FilterChip(
                                    selected = uiState.targetReps == 15,
                                    onClick = { onSelectTargetReps(15) },
                                    label = { Text("15 Reps") }
                                )
                            }
                        }
                    }

                    TactileCard(
                        containerColor = PromiseMeThemeTokens.colors.mintSuccessContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = PromiseMeThemeTokens.colors.mintSuccess
                            )
                            Text(
                                text = "100% On-Device Privacy: Camera frames are analyzed in memory and discarded immediately. Nothing is ever recorded or uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    PromisePrimaryButton(
                        text = if (hasCameraPermission) {
                            "Start ${uiState.exerciseType.displayName}"
                        } else {
                            "Enable Camera & Start"
                        },
                        onClick = onStartClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                QuickResetStage.CELEBRATION -> {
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
                                    "${uiState.targetReps} Reps Complete!"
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

                QuickResetStage.ACTIVE_CAMERA -> Unit
            }
        }
    }
}

@Composable
private fun ActivePoseCameraView(
    uiState: QuickResetUiState,
    onToggleCamera: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleDebugHud: () -> Unit,
    onStopCamera: () -> Unit,
    onPoseFrame: (PoseFrame) -> Unit,
    onNoPoseDetected: () -> Unit,
    onAnalyzerError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundImageAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }

    val analyzer = remember {
        PoseLandmarkerAnalyzer(
            context = context,
            onPoseFrame = onPoseFrame,
            onNoPoseDetected = onNoPoseDetected,
            onError = onAnalyzerError
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundImageAnalysis?.clearAnalyzer() }
            runCatching { boundCameraProvider?.unbindAll() }
            boundImageAnalysis = null
            boundCameraProvider = null
            analyzer.closeAsync(analysisExecutor)
        }
    }

    LaunchedEffect(uiState.useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener(
            {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also {
                        it.setAnalyzer(analysisExecutor, analyzer)
                    }

                val selector = if (uiState.useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                runCatching {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageAnalysis
                    )
                    boundCameraProvider = cameraProvider
                    boundImageAnalysis = imageAnalysis
                }.onFailure { err ->
                    onAnalyzerError(err.message ?: "Camera unavailable")
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Live green skeleton overlay showing detected body landmarks in real time
        if (uiState.showDebugHud && uiState.latestPoseFrame != null) {
            PoseSkeletonOverlay(
                frame = uiState.latestPoseFrame,
                mirrorX = uiState.useFrontCamera,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top HUD: Exercise title + Voice mute + Debug toggle + Camera flip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactileCard {
                    Text(
                        text = uiState.exerciseType.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onToggleVoice,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    ) {
                        Icon(
                            imageVector = if (uiState.isVoiceEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = "Toggle voice cues"
                        )
                    }
                    IconButton(
                        onClick = onToggleDebugHud,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = "Toggle skeleton debug overlay",
                            tint = if (uiState.showDebugHud) {
                                PromiseMeThemeTokens.colors.mintSuccess
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    IconButton(
                        onClick = onToggleCamera,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = "Switch camera"
                        )
                    }
                }
            }

            // Debug Telemetry Strip (Angle, Phase, Side)
            if (uiState.showDebugHud) {
                val angleLabel = uiState.currentAngleDeg?.let { "${it}°" } ?: "--"
                val sideLabel = uiState.detectedSide ?: "Searching..."
                MetricPillBadge(
                    text = "Angle: $angleLabel • Phase: ${uiState.phase.name} • Side: $sideLabel",
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Big High-Visibility Directional Symbol (readable from 6+ feet away)
        val isDownPhase = uiState.phase == RepPhase.DOWN
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 20.dp)
                .size(84.dp)
                .clip(CircleShape)
                .background(
                    if (isDownPhase) {
                        PromiseMeThemeTokens.colors.mintSuccess.copy(alpha = 0.92f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isDownPhase) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = if (isDownPhase) "Move up" else "Move down",
                tint = Color.White,
                modifier = Modifier.size(52.dp)
            )
        }

        // Bottom HUD: Rep Counter + Progress + Coaching + Stop
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TactileCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${uiState.repCount} / ${uiState.targetReps}",
                        style = PromiseMeNumericStyles.TimerDisplay,
                        color = PromiseMeThemeTokens.colors.mintSuccess
                    )
                    LinearProgressIndicator(
                        progress = {
                            (uiState.repCount.toFloat() / uiState.targetReps.coerceAtLeast(1).toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = PromiseMeThemeTokens.colors.mintSuccess,
                        trackColor = PromiseMeThemeTokens.colors.subtleDivider
                    )
                    Text(
                        text = uiState.formFeedback ?: "Keep going — steady pace!",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = PromiseMeThemeTokens.colors.secondaryText
                    )
                }
            }

            PromiseSecondaryButton(
                text = "Cancel",
                onClick = onStopCamera,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PoseSkeletonOverlay(
    frame: PoseFrame,
    mirrorX: Boolean,
    modifier: Modifier = Modifier
) {
    val minVis = PoseRepStateMachine.MIN_LANDMARK_VISIBILITY
    val boneColor = Color(0xFF22C58B)
    val jointColor = Color(0xFFFFB830)

    Canvas(modifier = modifier) {
        fun toOffset(pt: PoseLandmarkPoint): Offset {
            val x = if (mirrorX) (1f - pt.x) else pt.x
            return Offset(x * size.width, pt.y * size.height)
        }

        val connections = listOf(
            frame.leftShoulder to frame.rightShoulder,
            frame.leftShoulder to frame.leftElbow,
            frame.leftElbow to frame.leftWrist,
            frame.rightShoulder to frame.rightElbow,
            frame.rightElbow to frame.rightWrist,
            frame.leftShoulder to frame.leftHip,
            frame.rightShoulder to frame.rightHip,
            frame.leftHip to frame.rightHip,
            frame.leftHip to frame.leftKnee,
            frame.leftKnee to frame.leftAnkle,
            frame.rightHip to frame.rightKnee,
            frame.rightKnee to frame.rightAnkle
        )

        connections.forEach { (start, end) ->
            if (start.visibility >= minVis && end.visibility >= minVis) {
                drawLine(
                    color = boneColor,
                    start = toOffset(start),
                    end = toOffset(end),
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
            }
        }

        val points = listOf(
            frame.leftShoulder, frame.rightShoulder,
            frame.leftElbow, frame.rightElbow,
            frame.leftWrist, frame.rightWrist,
            frame.leftHip, frame.rightHip,
            frame.leftKnee, frame.rightKnee,
            frame.leftAnkle, frame.rightAnkle
        )
        points.forEach { pt ->
            if (pt.visibility >= minVis) {
                drawCircle(
                    color = jointColor,
                    radius = 12f,
                    center = toOffset(pt)
                )
            }
        }
    }
}
