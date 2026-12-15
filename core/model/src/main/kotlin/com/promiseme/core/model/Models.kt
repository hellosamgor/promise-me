package com.promiseme.core.model

/**
 * Real-world replacement habits supported by Promise-Me.
 *
 * Daily caps and base Reclaimed Points (RP) follow the Blueprint incentive matrix:
 * - [MOVE]: 30 RP for 15+ min, 40 RP for 30+ min (1x / day)
 * - [QUICK_RESET]: 15 RP for 15 valid reps (2x / day)
 * - [READ]: 30 RP for 15+ min, 40 RP for 30+ min (1x / day)
 * - [HANGOUT]: 40 RP for 2+ people live (1x / day, +10 RP with Circle peer tag in Phase 3)
 */
enum class HabitType(
    val storageKey: String,
    val displayName: String,
    val baseRp: Int,
    val extendedRp: Int,
    val dailyLimit: Int,
    val minDurationMins: Int
) {
    MOVE(
        storageKey = "MOVE",
        displayName = "Move",
        baseRp = 15,
        extendedRp = 30,
        dailyLimit = 1,
        minDurationMins = 15
    ),
    QUICK_RESET(
        storageKey = "QUICK_RESET",
        displayName = "Quick Reset",
        baseRp = 10,
        extendedRp = 10,
        dailyLimit = 2,
        minDurationMins = 1
    ),
    READ(
        storageKey = "READ",
        displayName = "Read",
        baseRp = 15,
        extendedRp = 30,
        dailyLimit = 1,
        minDurationMins = 15
    ),
    HANGOUT(
        storageKey = "HANGOUT",
        displayName = "Hangout",
        baseRp = 30,
        extendedRp = 30,
        dailyLimit = 1,
        minDurationMins = 15
    );

    companion object {
        fun fromStorageKey(key: String): HabitType =
            entries.firstOrNull { it.storageKey == key } ?: READ
    }
}

enum class SpiralTriggerReason(val storageKey: String) {
    CONTINUOUS_SESSION("CONTINUOUS_SESSION"),
    RAPID_REOPEN("RAPID_REOPEN"),
    PANIC_SHIELD("PANIC_SHIELD");

    companion object {
        fun fromStorageKey(key: String): SpiralTriggerReason =
            entries.firstOrNull { it.storageKey == key } ?: CONTINUOUS_SESSION
    }
}

enum class SpiralAction(val storageKey: String) {
    OFF_RAMP("OFF_RAMP"),
    SNOOZE_5M("SNOOZE_5M"),
    DISMISSED("DISMISSED");

    companion object {
        fun fromStorageKey(key: String): SpiralAction =
            entries.firstOrNull { it.storageKey == key } ?: DISMISSED
    }
}

data class MonitoredApp(
    val packageName: String,
    val appLabel: String,
    val maxSessionMins: Int = 15,
    val maxOpensPer20m: Int = 4,
    val isEnabled: Boolean = true
)

data class SpiralEvent(
    val id: Long = 0L,
    val packageName: String,
    val triggeredAt: Long,
    val triggerReason: SpiralTriggerReason,
    val actionTaken: SpiralAction
)

data class PersonalPact(
    val id: Int = 1,
    val noteText: String,
    val voiceMemoPath: String? = null,
    val updatedAt: Long = 0L
)

data class PanicShield(
    val id: Int = 1,
    val isActive: Boolean = false,
    val expiresAt: Long = 0L,
    val durationMins: Int = 0
) {
    fun isCurrentlyActive(nowMillis: Long): Boolean = isActive && expiresAt > nowMillis

    fun remainingMillis(nowMillis: Long): Long =
        if (isCurrentlyActive(nowMillis)) (expiresAt - nowMillis).coerceAtLeast(0L) else 0L
}

data class ProofLog(
    val id: Long = 0L,
    val habitType: HabitType,
    val pointsEarned: Int,
    val offRampBonus: Boolean,
    val durationMins: Int,
    val takeawayNote: String? = null,
    val externalRecordId: String? = null,
    val createdAt: Long,
    val syncedToCloud: Boolean = false
)

data class StreakState(
    val currentStreak: Int = 0,
    val restPassesBanked: Int = 0,
    val lastVerifiedDate: String? = null, // ISO-8601 yyyy-MM-dd
    val totalReclaimedPoints: Int = 0
) {
    companion object {
        const val DAYS_PER_REST_PASS = 5
        const val MAX_REST_PASSES = 2
    }
}

data class OffRampState(
    val isPending: Boolean = false,
    val expiresAtMillis: Long = 0L
) {
    fun isActive(nowMillis: Long): Boolean = isPending && expiresAtMillis > nowMillis

    companion object {
        const val OFF_RAMP_WINDOW_MILLIS = 20L * 60L * 1000L // 20 minutes
        const val OFF_RAMP_BONUS_RP = 5 // +5 bonus minutes banked
    }
}

/**
 * Curated preset of common short-form video / doomscroll apps for Guest Mode onboarding.
 */
object DefaultTargetApps {
    val presets: List<MonitoredApp> = listOf(
        MonitoredApp(packageName = "com.zhiliaoapp.musically", appLabel = "TikTok"),
        MonitoredApp(packageName = "com.instagram.android", appLabel = "Instagram"),
        MonitoredApp(packageName = "com.google.android.youtube", appLabel = "YouTube"),
        MonitoredApp(packageName = "com.snapchat.android", appLabel = "Snapchat"),
        MonitoredApp(packageName = "com.twitter.android", appLabel = "X / Twitter"),
        MonitoredApp(packageName = "com.reddit.frontpage", appLabel = "Reddit")
    )

    const val GUEST_MAX_MONITORED_APPS = 3
}

/**
 * Live in-memory runtime status published by SpiralMonitorService so the Dashboard
 * can clearly display whether Guard is active and how much view time remains.
 */
data class MonitorLiveStatus(
    val isRunning: Boolean = false,
    val isSharedPool: Boolean = true,
    val activeAppLabel: String? = null,
    val remainingViewSeconds: Int? = null,
    val limitSeconds: Int = 15 * 60,
    val snoozeRemainingSeconds: Int? = null
)

object MonitorRuntimeState {
    private val _status = kotlinx.coroutines.flow.MutableStateFlow(MonitorLiveStatus())
    val status: kotlinx.coroutines.flow.StateFlow<MonitorLiveStatus> = _status

    fun update(transform: (MonitorLiveStatus) -> MonitorLiveStatus) {
        _status.value = transform(_status.value)
    }

    fun setStopped() {
        _status.value = MonitorLiveStatus(isRunning = false)
    }
}
