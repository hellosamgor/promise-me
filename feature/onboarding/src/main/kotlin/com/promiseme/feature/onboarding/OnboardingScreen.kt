package com.promiseme.feature.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens
import com.promiseme.core.model.MonitoredApp

@Composable
fun OnboardingRoute(
    onOnboardingComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val requiresNotificationPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var hasNotificationPermission by remember {
        mutableStateOf(
            !requiresNotificationPerm || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions(
                    hasUsage = PermissionHelper.hasUsageStatsPermission(context),
                    hasOverlay = PermissionHelper.hasOverlayPermission(context)
                )
                if (requiresNotificationPerm) {
                    hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) {
            onOnboardingComplete()
        }
    }

    OnboardingScreen(
        uiState = uiState,
        noteTextFieldState = viewModel.noteTextFieldState,
        onAgeConfirmedChange = viewModel::setAgeConfirmed,
        onToggleApp = viewModel::toggleAppSelection,
        onSelectMaxSessionMins = viewModel::setMaxSessionMins,
        onSelectMaxOpensPer20m = viewModel::setMaxOpensPer20m,
        onSelectSharedLimit = viewModel::setSharedLimitEnabled,
        onGrantUsageAccess = { context.startActivity(PermissionHelper.createUsageAccessIntent()) },
        onGrantOverlay = { context.startActivity(PermissionHelper.createOverlayPermissionIntent(context)) },
        showNotificationPermissionCard = requiresNotificationPerm,
        hasNotificationPermission = hasNotificationPermission,
        onGrantNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onApplySuggestion = viewModel::applyNoteSuggestion,
        onNext = viewModel::nextStep,
        onBack = viewModel::previousStep,
        onFinish = viewModel::completeOnboarding
    )
}

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    noteTextFieldState: TextFieldState,
    onAgeConfirmedChange: (Boolean) -> Unit,
    onToggleApp: (String) -> Unit,
    onSelectMaxSessionMins: (Int) -> Unit,
    onSelectMaxOpensPer20m: (Int) -> Unit,
    onSelectSharedLimit: (Boolean) -> Unit,
    onGrantUsageAccess: () -> Unit,
    onGrantOverlay: () -> Unit,
    showNotificationPermissionCard: Boolean = false,
    hasNotificationPermission: Boolean = true,
    onGrantNotifications: () -> Unit = {},
    onApplySuggestion: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val stepIndex = uiState.step.ordinal + 1
    val totalSteps = OnboardingStep.entries.size

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Self-Pact",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    MetricPillBadge(
                        text = "$stepIndex / $totalSteps",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { stepIndex.toFloat() / totalSteps.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = PromiseMeThemeTokens.colors.subtleDivider
                )
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.step != OnboardingStep.WELCOME_AGE_GATE) {
                    PromiseSecondaryButton(
                        text = "Back",
                        onClick = onBack,
                        modifier = Modifier.weight(0.38f)
                    )
                }
                val isLast = uiState.step == OnboardingStep.NOTE_TO_FUTURE_ME
                val canAdvance = when (uiState.step) {
                    OnboardingStep.WELCOME_AGE_GATE -> uiState.isAge13PlusConfirmed
                    OnboardingStep.SELECT_APPS -> uiState.selectedPackages.isNotEmpty()
                    OnboardingStep.PERMISSIONS -> true
                    OnboardingStep.NOTE_TO_FUTURE_ME -> !uiState.isSaving
                }
                PromisePrimaryButton(
                    text = if (isLast) "Seal My Pact" else "Continue",
                    onClick = if (isLast) onFinish else onNext,
                    enabled = canAdvance,
                    modifier = Modifier.weight(0.62f)
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.step,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "onboardingStep"
        ) { step ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (step) {
                    OnboardingStep.WELCOME_AGE_GATE -> WelcomeStep(
                        isAgeConfirmed = uiState.isAge13PlusConfirmed,
                        onAgeConfirmedChange = onAgeConfirmedChange
                    )

                    OnboardingStep.SELECT_APPS -> SelectAppsStep(
                        apps = uiState.availableApps,
                        selectedPackages = uiState.selectedPackages,
                        maxSelectable = uiState.maxSelectableApps,
                        maxSessionMins = uiState.maxSessionMins,
                        maxOpensPer20m = uiState.maxOpensPer20m,
                        isSharedLimitEnabled = uiState.isSharedLimitEnabled,
                        onToggleApp = onToggleApp,
                        onSelectMaxSessionMins = onSelectMaxSessionMins,
                        onSelectMaxOpensPer20m = onSelectMaxOpensPer20m,
                        onSelectSharedLimit = onSelectSharedLimit
                    )

                    OnboardingStep.PERMISSIONS -> PermissionsStep(
                        hasUsage = uiState.hasUsagePermission,
                        hasOverlay = uiState.hasOverlayPermission,
                        showNotificationCard = showNotificationPermissionCard,
                        hasNotifications = hasNotificationPermission,
                        maxSessionMins = uiState.maxSessionMins,
                        maxOpensPer20m = uiState.maxOpensPer20m,
                        onGrantUsage = onGrantUsageAccess,
                        onGrantOverlay = onGrantOverlay,
                        onGrantNotifications = onGrantNotifications
                    )

                    OnboardingStep.NOTE_TO_FUTURE_ME -> NoteToFutureMeStep(
                        noteState = noteTextFieldState,
                        onApplySuggestion = onApplySuggestion
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    isAgeConfirmed: Boolean,
    onAgeConfirmedChange: (Boolean) -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Catch the scroll.\nKeep your time.",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = "Promise-Me is a self-directed digital pact — never parental control or surveillance. Everything stays 100% private on your phone.",
        style = MaterialTheme.typography.bodyLarge,
        color = PromiseMeThemeTokens.colors.secondaryText
    )

    TactileCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = PromiseMeThemeTokens.colors.mintSuccess,
                modifier = Modifier.size(28.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Guest Mode: 100% On-Device",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "No account needed. Your rules, notes, and app usage never leave this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
            }
        }
    }

    TactileCard(
        onClick = { onAgeConfirmedChange(!isAgeConfirmed) },
        containerColor = if (isAgeConfirmed) {
            PromiseMeThemeTokens.colors.mintSuccessContainer
        } else {
            PromiseMeThemeTokens.colors.cardSurface
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Checkbox(
                checked = isAgeConfirmed,
                onCheckedChange = onAgeConfirmedChange
            )
            Column {
                Text(
                    text = "I am 13 or older",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Promise-Me is built for self-aware teens (13+) making their own focus pact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectAppsStep(
    apps: List<MonitoredApp>,
    selectedPackages: Set<String>,
    maxSelectable: Int,
    maxSessionMins: Int,
    maxOpensPer20m: Int,
    isSharedLimitEnabled: Boolean,
    onToggleApp: (String) -> Unit,
    onSelectMaxSessionMins: (Int) -> Unit,
    onSelectMaxOpensPer20m: (Int) -> Unit,
    onSelectSharedLimit: (Boolean) -> Unit
) {
    Text(
        text = "Which apps pull you into spirals?",
        style = MaterialTheme.typography.headlineMedium
    )
    Text(
        text = "Pick up to $maxSelectable apps in Guest Mode and choose when you want your gentle check-in to appear.",
        style = MaterialTheme.typography.bodyMedium,
        color = PromiseMeThemeTokens.colors.secondaryText
    )

    TactileCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Limit Scope",
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = isSharedLimitEnabled,
                    onClick = { onSelectSharedLimit(true) },
                    label = { Text("Shared Pool (Simple)") }
                )
                FilterChip(
                    selected = !isSharedLimitEnabled,
                    onClick = { onSelectSharedLimit(false) },
                    label = { Text("Per-App") }
                )
            }
            Text(
                text = if (isSharedLimitEnabled) {
                    "All watched apps share one combined timer — hopping from TikTok to Reels keeps the same clock ticking."
                } else {
                    "Each watched app gets its own separate timer and re-open count."
                },
                style = MaterialTheme.typography.bodySmall,
                color = PromiseMeThemeTokens.colors.secondaryText
            )

            Text(
                text = "Check-In After Continuous Scroll",
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(1 to "1m (Test)", 5 to "5m", 15 to "15m", 30 to "30m").forEach { (mins, label) ->
                    FilterChip(
                        selected = maxSessionMins == mins,
                        onClick = { onSelectMaxSessionMins(mins) },
                        label = { Text(label) }
                    )
                }
            }

            Text(
                text = "Or Rapid Re-Opens (within 20m)",
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(2 to "2x (Test)", 4 to "4x", 6 to "6x", 0 to "Off").forEach { (opens, label) ->
                    FilterChip(
                        selected = maxOpensPer20m == opens,
                        onClick = { onSelectMaxOpensPer20m(opens) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        MetricPillBadge(
            text = "${selectedPackages.size} / $maxSelectable selected",
            containerColor = PromiseMeThemeTokens.colors.amberStreakContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    }

    val limitSummary = if (maxOpensPer20m > 0) {
        "Check-in at ${maxSessionMins}m or ${maxOpensPer20m} opens / 20m"
    } else {
        "Check-in after ${maxSessionMins}m continuous use"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        apps.forEach { app ->
            val selected = app.packageName in selectedPackages
            TactileCard(
                onClick = { onToggleApp(app.packageName) },
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    PromiseMeThemeTokens.colors.cardSurface
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.appLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = limitSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = PromiseMeThemeTokens.colors.secondaryText
                        )
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onToggleApp(app.packageName) },
                        label = { Text(if (selected) "Watching" else "Add") }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionsStep(
    hasUsage: Boolean,
    hasOverlay: Boolean,
    showNotificationCard: Boolean,
    hasNotifications: Boolean,
    maxSessionMins: Int,
    maxOpensPer20m: Int,
    onGrantUsage: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantNotifications: () -> Unit
) {
    val minUnit = if (maxSessionMins == 1) "1 minute" else "$maxSessionMins minutes"
    val usageDescription = if (maxOpensPer20m > 0) {
        "Lets Promise-Me notice when a selected app has been open for $minUnit or reopened $maxOpensPer20m times in 20 minutes."
    } else {
        "Lets Promise-Me notice when a selected app has been open for $minUnit."
    }

    Text(
        text = "Two quick permissions",
        style = MaterialTheme.typography.headlineMedium
    )
    Text(
        text = "Promise-Me uses standard Usage Access & Overlay permissions (never invasive Accessibility services) and pauses completely whenever your screen is off.",
        style = MaterialTheme.typography.bodyMedium,
        color = PromiseMeThemeTokens.colors.secondaryText
    )

    PermissionCard(
        icon = Icons.Rounded.QueryStats,
        title = "Usage Access",
        description = usageDescription,
        isGranted = hasUsage,
        onGrantClick = onGrantUsage
    )

    PermissionCard(
        icon = Icons.Rounded.Layers,
        title = "Draw Over Other Apps",
        description = "Lets your calm \"Note to Future Me\" check-in appear right when a scroll spiral starts.",
        isGranted = hasOverlay,
        onGrantClick = onGrantOverlay
    )

    if (showNotificationCard) {
        PermissionCard(
            icon = Icons.Rounded.Notifications,
            title = "Guard Notification (Stop Anytime)",
            description = "Keeps the one-tap \"Stop Guard\" notification visible in your status bar on Android 13+.",
            isGranted = hasNotifications,
            onGrantClick = onGrantNotifications
        )
    }

    if (!hasUsage || !hasOverlay) {
        Text(
            text = "You can also continue now and enable these anytime from your dashboard.",
            style = MaterialTheme.typography.bodySmall,
            color = PromiseMeThemeTokens.colors.secondaryText
        )
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    TactileCard(
        containerColor = if (isGranted) {
            PromiseMeThemeTokens.colors.mintSuccessContainer
        } else {
            PromiseMeThemeTokens.colors.cardSurface
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (isGranted) {
                    PromiseMeThemeTokens.colors.mintSuccess
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(28.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )
                if (!isGranted) {
                    TextButton(
                        onClick = onGrantClick,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Open Android Settings ->")
                    }
                } else {
                    Text(
                        text = "Enabled",
                        style = MaterialTheme.typography.labelLarge,
                        color = PromiseMeThemeTokens.colors.mintSuccess
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteToFutureMeStep(
    noteState: TextFieldState,
    onApplySuggestion: (String) -> Unit
) {
    val suggestions = listOf(
        "Hey future me — put the phone down for 15 mins and read a chapter.",
        "You'll feel way better after moving around than after 20 more videos.",
        "Nice catch. Close the feed and grab some water first."
    )

    Text(
        text = "Write a note to Future You",
        style = MaterialTheme.typography.headlineMedium
    )
    Text(
        text = "When a spiral kicks in, you'll see your own words — never a guilt trip.",
        style = MaterialTheme.typography.bodyMedium,
        color = PromiseMeThemeTokens.colors.secondaryText
    )

    TactileCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Note to Future Me",
                style = MaterialTheme.typography.titleMedium
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            state = noteState,
            modifier = Modifier.fillMaxWidth(),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 6),
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("What do you want to remind yourself?") }
        )
    }

    Text(
        text = "Need inspiration? Tap a starter:",
        style = MaterialTheme.typography.labelLarge,
        color = PromiseMeThemeTokens.colors.secondaryText
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        suggestions.forEach { idea ->
            SuggestionChip(
                onClick = { onApplySuggestion(idea) },
                label = { Text(idea, maxLines = 1) }
            )
        }
    }
}
