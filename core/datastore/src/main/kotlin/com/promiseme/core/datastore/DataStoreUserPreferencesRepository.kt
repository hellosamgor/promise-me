package com.promiseme.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.promiseme.core.model.OffRampState
import com.promiseme.core.model.StreakState
import com.promiseme.core.model.repository.TimeProvider
import com.promiseme.core.model.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.promiseMeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "promise_me_preferences"
)

@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: TinkCryptoManager
) : UserPreferencesRepository {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val AGE_VERIFIED = booleanPreferencesKey("age_verified")
        val DARK_MODE = stringPreferencesKey("dark_mode_setting") // "light" | "dark" | absent
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val REST_PASSES_BANKED = intPreferencesKey("rest_passes_banked")
        val LAST_VERIFIED_DATE = stringPreferencesKey("last_verified_date")
        val TOTAL_RECLAIMED_POINTS = intPreferencesKey("total_reclaimed_points")
        val OFF_RAMP_PENDING = booleanPreferencesKey("off_ramp_pending")
        val OFF_RAMP_EXPIRES_AT = longPreferencesKey("off_ramp_expires_at")
        val BANKED_MINUTES = intPreferencesKey("banked_minutes")
        val SHARED_LIMIT_ENABLED = booleanPreferencesKey("shared_limit_enabled")
        val DAILY_USAGE_DATE = stringPreferencesKey("daily_usage_date")
        fun dailyUsedSecondsKey(trackingKey: String) = intPreferencesKey("daily_used_sec_$trackingKey")
    }

    override val isOnboardingCompleted: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[Keys.ONBOARDING_COMPLETED] ?: false }

    override val isAgeVerified: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[Keys.AGE_VERIFIED] ?: false }

    override val isDarkModeEnabled: Flow<Boolean?> =
        dataStore.data.map { prefs ->
            when (prefs[Keys.DARK_MODE]) {
                "dark" -> true
                "light" -> false
                else -> null
            }
        }

    override val streakState: Flow<StreakState> =
        dataStore.data.map { prefs -> prefs.toStreakState() }

    override val offRampState: Flow<OffRampState> =
        dataStore.data.map { prefs ->
            OffRampState(
                isPending = prefs[Keys.OFF_RAMP_PENDING] ?: false,
                expiresAtMillis = prefs[Keys.OFF_RAMP_EXPIRES_AT] ?: 0L
            )
        }

    override val bankedMinutes: Flow<Int> =
        dataStore.data.map { prefs -> (prefs[Keys.BANKED_MINUTES] ?: 0).coerceAtLeast(0) }

    override val isSharedLimitEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[Keys.SHARED_LIMIT_ENABLED] ?: true }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setAgeVerified(verified: Boolean) {
        dataStore.edit { it[Keys.AGE_VERIFIED] = verified }
    }

    override suspend fun setDarkModeEnabled(enabled: Boolean?) {
        dataStore.edit { prefs ->
            when (enabled) {
                true -> prefs[Keys.DARK_MODE] = "dark"
                false -> prefs[Keys.DARK_MODE] = "light"
                null -> prefs.remove(Keys.DARK_MODE)
            }
        }
    }

    override suspend fun getStreakState(): StreakState =
        dataStore.data.first().toStreakState()

    override suspend fun updateStreakState(state: StreakState) {
        dataStore.edit { prefs ->
            prefs[Keys.CURRENT_STREAK] = state.currentStreak
            prefs[Keys.REST_PASSES_BANKED] = state.restPassesBanked
            prefs[Keys.TOTAL_RECLAIMED_POINTS] = state.totalReclaimedPoints
            val verifiedDate = state.lastVerifiedDate
            if (verifiedDate != null) {
                prefs[Keys.LAST_VERIFIED_DATE] = cryptoManager.encrypt(verifiedDate)
            } else {
                prefs.remove(Keys.LAST_VERIFIED_DATE)
            }
        }
    }

    override suspend fun getOffRampState(): OffRampState = offRampState.first()

    override suspend fun setOffRampPending(expiresAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.OFF_RAMP_PENDING] = true
            prefs[Keys.OFF_RAMP_EXPIRES_AT] = expiresAtMillis
        }
    }

    override suspend fun clearOffRampPending() {
        dataStore.edit { prefs ->
            prefs[Keys.OFF_RAMP_PENDING] = false
            prefs[Keys.OFF_RAMP_EXPIRES_AT] = 0L
        }
    }

    override suspend fun getBankedMinutes(): Int = bankedMinutes.first()

    override suspend fun addBankedMinutes(minutes: Int) {
        if (minutes <= 0) return
        dataStore.edit { prefs ->
            val current = (prefs[Keys.BANKED_MINUTES] ?: 0).coerceAtLeast(0)
            prefs[Keys.BANKED_MINUTES] = current + minutes
        }
    }

    override suspend fun spendBankedMinutes(minutes: Int): Int {
        if (minutes <= 0) return 0
        var spent = 0
        dataStore.edit { prefs ->
            val current = (prefs[Keys.BANKED_MINUTES] ?: 0).coerceAtLeast(0)
            spent = minutes.coerceAtMost(current)
            prefs[Keys.BANKED_MINUTES] = (current - spent).coerceAtLeast(0)
        }
        return spent
    }

    override suspend fun getSharedLimitEnabled(): Boolean = isSharedLimitEnabled.first()

    override suspend fun setSharedLimitEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SHARED_LIMIT_ENABLED] = enabled
        }
    }

    override suspend fun getDailyUsedViewSeconds(dateKey: String, trackingKey: String): Int {
        val prefs = dataStore.data.first()
        if (prefs[Keys.DAILY_USAGE_DATE] != dateKey) return 0
        return (prefs[Keys.dailyUsedSecondsKey(trackingKey)] ?: 0).coerceAtLeast(0)
    }

    override suspend fun setDailyUsedViewSeconds(dateKey: String, trackingKey: String, seconds: Int) {
        dataStore.edit { prefs ->
            val previousDate = prefs[Keys.DAILY_USAGE_DATE]
            if (previousDate != null && previousDate != dateKey) {
                // New calendar day: clear yesterday's daily_used_sec_* counters
                prefs.asMap().keys
                    .filter { it.name.startsWith("daily_used_sec_") }
                    .forEach { prefs.remove(it) }
            }
            prefs[Keys.DAILY_USAGE_DATE] = dateKey
            prefs[Keys.dailyUsedSecondsKey(trackingKey)] = seconds.coerceAtLeast(0)
        }
    }

    private fun Preferences.toStreakState(): StreakState {
        val rawDate = this[Keys.LAST_VERIFIED_DATE]
        val decryptedDate = rawDate?.let { cryptoManager.decrypt(it) }?.takeIf { it.isNotBlank() }
        return StreakState(
            currentStreak = this[Keys.CURRENT_STREAK] ?: 0,
            restPassesBanked = this[Keys.REST_PASSES_BANKED] ?: 0,
            lastVerifiedDate = decryptedDate,
            totalReclaimedPoints = this[Keys.TOTAL_RECLAIMED_POINTS] ?: 0
        )
    }
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun today(): LocalDate = LocalDate.now()
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.promiseMeDataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreBindingsModule {
    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(
        impl: DataStoreUserPreferencesRepository
    ): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider
}
