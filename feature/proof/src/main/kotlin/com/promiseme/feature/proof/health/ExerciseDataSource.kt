package com.promiseme.feature.proof.health

import android.content.Context
import android.os.SystemClock
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

enum class HealthConnectAvailability {
    AVAILABLE,
    UNAVAILABLE,
    PROVIDER_UPDATE_REQUIRED
}

data class ExerciseSessionSummary(
    val externalRecordId: String,
    val title: String,
    val durationMins: Int,
    val endTimeMillis: Long
)

interface ExerciseDataSource {
    val requiredPermissions: Set<String>
    fun getAvailability(): HealthConnectAvailability
    suspend fun hasExercisePermission(): Boolean
    suspend fun readTodayExerciseSessions(
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): List<ExerciseSessionSummary>
}

/**
 * Monotonic elapsed-realtime clock abstraction so the fallback workout timer
 * survives screen-off / locked pocket accurately and stays unit-testable.
 */
interface ElapsedRealtimeProvider {
    fun elapsedRealtimeMillis(): Long
}

@Singleton
class AndroidElapsedRealtimeProvider @Inject constructor() : ElapsedRealtimeProvider {
    override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
}

@Singleton
class HealthConnectExerciseDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) : ExerciseDataSource {

    // Least privilege: Phase 2 only reads ExerciseSessionRecord
    override val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )

    override fun getAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    override suspend fun hasExercisePermission(): Boolean {
        if (getAvailability() != HealthConnectAvailability.AVAILABLE) return false
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            requiredPermissions.all { it in granted }
        }.getOrDefault(false)
    }

    override suspend fun readTodayExerciseSessions(
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): List<ExerciseSessionSummary> {
        if (getAvailability() != HealthConnectAvailability.AVAILABLE) return emptyList()
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val request = ReadRecordsRequest(
                recordType = ExerciseSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(
                    Instant.ofEpochMilli(startOfDayMillis),
                    Instant.ofEpochMilli(endOfDayMillis)
                )
            )
            val response = client.readRecords(request)
            response.records.map { record ->
                val mins = Duration.between(record.startTime, record.endTime).toMinutes().toInt()
                ExerciseSessionSummary(
                    externalRecordId = record.metadata.id,
                    title = record.title?.takeIf { it.isNotBlank() } ?: "Workout Session",
                    durationMins = mins.coerceAtLeast(1),
                    endTimeMillis = record.endTime.toEpochMilli()
                )
            }.sortedByDescending { it.durationMins }
        }.getOrDefault(emptyList())
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ProofHealthModule {
    @Binds
    @Singleton
    abstract fun bindExerciseDataSource(
        impl: HealthConnectExerciseDataSource
    ): ExerciseDataSource

    @Binds
    @Singleton
    abstract fun bindElapsedRealtimeProvider(
        impl: AndroidElapsedRealtimeProvider
    ): ElapsedRealtimeProvider
}
