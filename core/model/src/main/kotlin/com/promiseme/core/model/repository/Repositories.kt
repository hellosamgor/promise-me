package com.promiseme.core.model.repository

import com.promiseme.core.model.HabitType
import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.PersonalPact
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.SpiralEvent
import com.promiseme.core.model.StreakState
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Clean abstraction for time so domain use cases remain 100% deterministic under unit tests.
 */
interface TimeProvider {
    fun nowMillis(): Long
    fun today(): LocalDate
}

/**
 * Local-only repository for monitored app rules, spiral events, and panic shield state.
 * Per privacy-by-design, none of this data ever leaves the device.
 */
interface MonitorRepository {
    fun observeMonitoredApps(): Flow<List<MonitoredApp>>
    suspend fun getMonitoredApps(): List<MonitoredApp>
    suspend fun saveMonitoredApps(apps: List<MonitoredApp>)
    suspend fun upsertMonitoredApp(app: MonitoredApp)
    suspend fun deleteMonitoredApp(packageName: String)

    fun observePanicShield(): Flow<PanicShield>
    suspend fun getPanicShield(): PanicShield
    suspend fun activatePanicShield(durationMins: Int, nowMillis: Long)
    suspend fun deactivatePanicShield()

    fun observeRecentSpiralEvents(limit: Int = 50): Flow<List<SpiralEvent>>
    suspend fun logSpiralEvent(event: SpiralEvent): Long
}

/**
 * Local-only repository for the user's "Note to Future Me" self-pact.
 */
interface PactRepository {
    fun observePersonalPact(): Flow<PersonalPact?>
    suspend fun getPersonalPact(): PersonalPact?
    suspend fun savePersonalPact(pact: PersonalPact)
}

/**
 * Decoupled Habit Proof repository contract.
 * Phase 1 uses local Room storage; Phases 2 & 3 plug in Health Connect & Cloud Sync adapters.
 */
interface HabitRepository {
    fun observeProofLogs(): Flow<List<ProofLog>>
    fun observeTodayProofLogs(startOfDayMillis: Long, endOfDayMillis: Long): Flow<List<ProofLog>>
    suspend fun getTodayProofLogs(startOfDayMillis: Long, endOfDayMillis: Long): List<ProofLog>
    suspend fun getCountForHabitToday(
        habitType: HabitType,
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): Int
    suspend fun hasExternalRecord(externalRecordId: String): Boolean
    suspend fun insertProofLog(log: ProofLog): Long
}

/**
 * Encrypted/local preferences repository for Guest Mode state, streak tracking, and theme mode.
 */
interface UserPreferencesRepository {
    val isOnboardingCompleted: Flow<Boolean>
    val isAgeVerified: Flow<Boolean>
    val isDarkModeEnabled: Flow<Boolean?>
    val streakState: Flow<StreakState>
    val offRampState: Flow<OffRampState>
    val bankedMinutes: Flow<Int>
    val isSharedLimitEnabled: Flow<Boolean>

    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setAgeVerified(verified: Boolean)
    suspend fun setDarkModeEnabled(enabled: Boolean?)
    suspend fun getStreakState(): StreakState
    suspend fun updateStreakState(state: StreakState)
    suspend fun getOffRampState(): OffRampState
    suspend fun setOffRampPending(expiresAtMillis: Long)
    suspend fun clearOffRampPending()
    suspend fun getBankedMinutes(): Int
    suspend fun addBankedMinutes(minutes: Int)
    suspend fun spendBankedMinutes(minutes: Int): Int
    suspend fun getSharedLimitEnabled(): Boolean
    suspend fun setSharedLimitEnabled(enabled: Boolean)
    suspend fun getDailyUsedViewSeconds(dateKey: String, trackingKey: String): Int
    suspend fun setDailyUsedViewSeconds(dateKey: String, trackingKey: String, seconds: Int)
}
