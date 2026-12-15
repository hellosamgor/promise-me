package com.promiseme.feature.monitor

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.promiseme.core.designsystem.component.MetricPillBadge
import com.promiseme.core.designsystem.component.PromisePrimaryButton
import com.promiseme.core.designsystem.component.PromiseSecondaryButton
import com.promiseme.core.designsystem.component.TactileCard
import com.promiseme.core.designsystem.theme.PromiseMeTheme
import com.promiseme.core.designsystem.theme.PromiseMeThemeTokens
import com.promiseme.core.model.SpiralTriggerReason

/**
 * Manages the WindowManager Compose overlay (TYPE_APPLICATION_OVERLAY) that surfaces
 * the user's "Note to Future Me" with calm, anti-shame Off-Ramp & Snooze actions.
 */
class SpiralOverlayController(
    private val context: Context
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null

    val isShowing: Boolean get() = overlayView != null

    fun show(
        appLabel: String,
        noteToFutureMe: String,
        reason: SpiralTriggerReason,
        snoozeDurationMillis: Long,
        snoozesRemaining: Int,
        bankedMinutes: Int,
        isDarkMode: Boolean,
        onTakeOffRamp: () -> Unit,
        onSpendBankedMinutes: (Int) -> Unit,
        onSnooze: () -> Unit,
        onCloseApp: () -> Unit
    ) {
        if (isShowing || !Settings.canDrawOverlays(context)) return

        val lifecycleOwner = OverlayLifecycleOwner().apply {
            performCreate()
            performStart()
            performResume()
        }
        overlayLifecycleOwner = lifecycleOwner

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                PromiseMeTheme(darkTheme = isDarkMode) {
                    SpiralCheckInOverlayContent(
                        appLabel = appLabel,
                        noteToFutureMe = noteToFutureMe,
                        reason = reason,
                        snoozeDurationMillis = snoozeDurationMillis,
                        snoozesRemaining = snoozesRemaining,
                        bankedMinutes = bankedMinutes,
                        onTakeOffRamp = {
                            dismiss()
                            onTakeOffRamp()
                        },
                        onSpendBankedMinutes = { mins ->
                            dismiss()
                            onSpendBankedMinutes(mins)
                        },
                        onSnooze = {
                            dismiss()
                            onSnooze()
                        },
                        onCloseApp = {
                            dismiss()
                            onCloseApp()
                        }
                    )
                }
            }
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        runCatching {
            windowManager.addView(composeView, params)
            overlayView = composeView
        }.onFailure {
            lifecycleOwner.performDestroy()
            overlayLifecycleOwner = null
        }
    }

    fun dismiss() {
        val view = overlayView ?: return
        runCatching {
            windowManager.removeView(view)
        }
        overlayLifecycleOwner?.performDestroy()
        overlayView = null
        overlayLifecycleOwner = null
    }
}

@Composable
private fun SpiralCheckInOverlayContent(
    appLabel: String,
    noteToFutureMe: String,
    reason: SpiralTriggerReason,
    snoozeDurationMillis: Long,
    snoozesRemaining: Int,
    bankedMinutes: Int,
    onTakeOffRamp: () -> Unit,
    onSpendBankedMinutes: (Int) -> Unit,
    onSnooze: () -> Unit,
    onCloseApp: () -> Unit
) {
    val canSnooze = reason != SpiralTriggerReason.PANIC_SHIELD && snoozesRemaining > 0
    val reasonSubtitle = when {
        reason == SpiralTriggerReason.PANIC_SHIELD -> "Your Panic Shield is active on $appLabel."
        reason == SpiralTriggerReason.RAPID_REOPEN -> "You've reopened $appLabel multiple times in 20 min."
        snoozesRemaining <= 0 -> "You've reached today's limit and used all 3 extensions on $appLabel."
        else -> "You've reached today's view limit on $appLabel."
    }

    val snoozeLabel = if (canSnooze) {
        val totalSec = (snoozeDurationMillis / 1_000L).toInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        val durationText = when {
            mins > 0 && secs > 0 -> "${mins}m ${secs}s More"
            mins == 1 -> "1 More Minute"
            mins > 1 -> "$mins More Minutes"
            else -> "$secs More Seconds"
        }
        "$durationText ($snoozesRemaining left)"
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        TactileCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SelfImprovement,
                    contentDescription = null,
                    tint = PromiseMeThemeTokens.colors.calmIndigo,
                    modifier = Modifier.size(44.dp)
                )

                MetricPillBadge(
                    text = "Quick Check-In",
                    containerColor = PromiseMeThemeTokens.colors.calmIndigoContainer,
                    contentColor = PromiseMeThemeTokens.colors.calmIndigo
                )

                Text(
                    text = "Nice catch. Ready for a quick reset?",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = reasonSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = PromiseMeThemeTokens.colors.secondaryText
                )

                TactileCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "NOTE TO FUTURE ME",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "\"$noteToFutureMe\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                PromisePrimaryButton(
                    text = "Take the Off-Ramp (+5 min)",
                    onClick = onTakeOffRamp,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = PromiseMeThemeTokens.colors.mintSuccess
                )

                if (reason != SpiralTriggerReason.PANIC_SHIELD && bankedMinutes > 0) {
                    val spendChunk = bankedMinutes.coerceAtMost(5)
                    PromisePrimaryButton(
                        text = "Use $spendChunk Banked Min (${bankedMinutes}m left)",
                        onClick = { onSpendBankedMinutes(spendChunk) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (snoozeLabel != null) {
                    PromiseSecondaryButton(
                        text = snoozeLabel,
                        onClick = onSnooze,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                PromiseSecondaryButton(
                    text = "Close $appLabel (Go Home)",
                    onClick = onCloseApp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun performCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun performStart() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    fun performResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun performDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
