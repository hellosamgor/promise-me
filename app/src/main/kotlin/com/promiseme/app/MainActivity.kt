package com.promiseme.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.promiseme.core.designsystem.theme.PromiseMeTheme
import com.promiseme.core.model.repository.UserPreferencesRepository
import com.promiseme.feature.dashboard.DashboardRoute
import com.promiseme.feature.monitor.SpiralMonitorService
import com.promiseme.feature.onboarding.OnboardingRoute
import com.promiseme.feature.proof.breathe.BreatheHydrateRoute
import com.promiseme.feature.proof.health.ExerciseSyncRoute
import com.promiseme.feature.proof.pose.QuickResetRoute
import com.promiseme.feature.proof.reading.ReadingHabitRoute
import com.promiseme.feature.stats.StatsRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.serialization.Serializable
import javax.inject.Inject

// Type-safe Navigation Compose routes
@Serializable
data object OnboardingDestination

@Serializable
data object DashboardDestination

@Serializable
data object ReadingHabitDestination

@Serializable
data object ExerciseSyncDestination

@Serializable
data object QuickResetDestination

@Serializable
data object BreatheHydrateDestination

@Serializable
data object StatsDestination

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var userPreferencesRepository: UserPreferencesRepository

    private var pendingOpenOffRamp by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingOpenOffRamp = intent?.getBooleanExtra(SpiralMonitorService.EXTRA_OPEN_OFF_RAMP, false) == true

        setContent {
            val isDarkMode by userPreferencesRepository.isDarkModeEnabled
                .collectAsStateWithLifecycle(initialValue = false)
            val isOnboardingCompleted by userPreferencesRepository.isOnboardingCompleted
                .collectAsStateWithLifecycle(initialValue = null)

            PromiseMeTheme(darkTheme = isDarkMode ?: false) {
                if (isOnboardingCompleted != null) {
                    PromiseMeNavHost(
                        isOnboardingCompleted = isOnboardingCompleted == true,
                        openOffRamp = pendingOpenOffRamp,
                        onConsumedOffRamp = {
                            pendingOpenOffRamp = false
                            intent?.removeExtra(SpiralMonitorService.EXTRA_OPEN_OFF_RAMP)
                        },
                        onStartMonitorService = { SpiralMonitorService.start(this) },
                        onStopMonitorService = { SpiralMonitorService.stop(this) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(SpiralMonitorService.EXTRA_OPEN_OFF_RAMP, false)) {
            pendingOpenOffRamp = true
        }
    }
}

@Composable
private fun PromiseMeNavHost(
    isOnboardingCompleted: Boolean,
    openOffRamp: Boolean,
    onConsumedOffRamp: () -> Unit,
    onStartMonitorService: () -> Unit,
    onStopMonitorService: () -> Unit
) {
    val navController = rememberNavController()
    val startDestination: Any = if (isOnboardingCompleted) {
        DashboardDestination
    } else {
        OnboardingDestination
    }

    LaunchedEffect(openOffRamp, isOnboardingCompleted) {
        if (openOffRamp && isOnboardingCompleted) {
            navController.navigate(DashboardDestination) {
                launchSingleTop = true
                popUpTo<DashboardDestination> { inclusive = false }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable<OnboardingDestination> {
            OnboardingRoute(
                onOnboardingComplete = {
                    onStartMonitorService()
                    val poppedToExistingDashboard = navController.popBackStack<DashboardDestination>(inclusive = false)
                    if (!poppedToExistingDashboard) {
                        navController.navigate(DashboardDestination) {
                            launchSingleTop = true
                            popUpTo<OnboardingDestination> { inclusive = true }
                        }
                    }
                }
            )
        }

        composable<DashboardDestination> {
            DashboardRoute(
                openOffRampChooser = openOffRamp,
                onDismissOffRampChooser = onConsumedOffRamp,
                onStartReading = {
                    onConsumedOffRamp()
                    navController.navigate(ReadingHabitDestination)
                },
                onStartExerciseSync = {
                    onConsumedOffRamp()
                    navController.navigate(ExerciseSyncDestination)
                },
                onStartQuickReset = {
                    onConsumedOffRamp()
                    navController.navigate(QuickResetDestination)
                },
                onStartBreathe = {
                    onConsumedOffRamp()
                    navController.navigate(BreatheHydrateDestination)
                },
                onOpenStats = {
                    navController.navigate(StatsDestination)
                },
                onEditPact = {
                    navController.navigate(OnboardingDestination)
                },
                onEnsureMonitorRunning = onStartMonitorService,
                onStopMonitor = onStopMonitorService
            )
        }

        composable<ReadingHabitDestination> {
            ReadingHabitRoute(
                onBackToDashboard = {
                    navController.popBackStack()
                }
            )
        }

        composable<ExerciseSyncDestination> {
            ExerciseSyncRoute(
                onBackToDashboard = {
                    navController.popBackStack()
                }
            )
        }

        composable<QuickResetDestination> {
            QuickResetRoute(
                onBackToDashboard = {
                    navController.popBackStack()
                }
            )
        }

        composable<BreatheHydrateDestination> {
            BreatheHydrateRoute(
                onBackToDashboard = {
                    navController.popBackStack()
                }
            )
        }

        composable<StatsDestination> {
            StatsRoute(
                onBackToDashboard = {
                    navController.popBackStack()
                }
            )
        }
    }
}
