package com.promiseme.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.PersonalPact
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.SpiralAction
import com.promiseme.core.model.SpiralEvent
import com.promiseme.core.model.SpiralTriggerReason

@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val maxSessionMins: Int = 15,
    val maxOpensPer20m: Int = 4,
    val isEnabled: Boolean = true
)

@Entity(tableName = "spiral_events")
data class SpiralEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val triggeredAt: Long,
    val triggerReason: String, // "CONTINUOUS_SESSION" | "RAPID_REOPEN" | "PANIC_SHIELD"
    val actionTaken: String    // "OFF_RAMP" | "SNOOZE_5M" | "DISMISSED"
)

@Entity(tableName = "personal_pact")
data class PersonalPactEntity(
    @PrimaryKey val id: Int = 1,
    val noteText: String,
    val voiceMemoPath: String?,
    val updatedAt: Long
)

@Entity(tableName = "panic_shield")
data class PanicShieldEntity(
    @PrimaryKey val id: Int = 1,
    val isActive: Boolean,
    val expiresAt: Long,
    val durationMins: Int
)

@Entity(tableName = "local_proof_logs")
data class LocalProofLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitType: String,      // "MOVE" | "QUICK_RESET" | "READ" | "HANGOUT"
    val pointsEarned: Int,
    val offRampBonus: Boolean,
    val durationMins: Int,
    val takeawayNote: String? = null,
    val externalRecordId: String? = null,
    val createdAt: Long,
    val syncedToCloud: Boolean = false
)

// Mappers between Room entities and pure Kotlin domain models

fun MonitoredAppEntity.toModel() = MonitoredApp(
    packageName = packageName,
    appLabel = appLabel,
    maxSessionMins = maxSessionMins,
    maxOpensPer20m = maxOpensPer20m,
    isEnabled = isEnabled
)

fun MonitoredApp.toEntity() = MonitoredAppEntity(
    packageName = packageName,
    appLabel = appLabel,
    maxSessionMins = maxSessionMins,
    maxOpensPer20m = maxOpensPer20m,
    isEnabled = isEnabled
)

fun SpiralEventEntity.toModel() = SpiralEvent(
    id = id,
    packageName = packageName,
    triggeredAt = triggeredAt,
    triggerReason = SpiralTriggerReason.fromStorageKey(triggerReason),
    actionTaken = SpiralAction.fromStorageKey(actionTaken)
)

fun SpiralEvent.toEntity() = SpiralEventEntity(
    id = id,
    packageName = packageName,
    triggeredAt = triggeredAt,
    triggerReason = triggerReason.storageKey,
    actionTaken = actionTaken.storageKey
)

fun PersonalPactEntity.toModel() = PersonalPact(
    id = id,
    noteText = noteText,
    voiceMemoPath = voiceMemoPath,
    updatedAt = updatedAt
)

fun PersonalPact.toEntity() = PersonalPactEntity(
    id = id,
    noteText = noteText,
    voiceMemoPath = voiceMemoPath,
    updatedAt = updatedAt
)

fun PanicShieldEntity.toModel() = PanicShield(
    id = id,
    isActive = isActive,
    expiresAt = expiresAt,
    durationMins = durationMins
)

fun PanicShield.toEntity() = PanicShieldEntity(
    id = id,
    isActive = isActive,
    expiresAt = expiresAt,
    durationMins = durationMins
)

fun LocalProofLogEntity.toModel() = ProofLog(
    id = id,
    habitType = HabitType.fromStorageKey(habitType),
    pointsEarned = pointsEarned,
    offRampBonus = offRampBonus,
    durationMins = durationMins,
    takeawayNote = takeawayNote,
    externalRecordId = externalRecordId,
    createdAt = createdAt,
    syncedToCloud = syncedToCloud
)

fun ProofLog.toEntity() = LocalProofLogEntity(
    id = id,
    habitType = habitType.storageKey,
    pointsEarned = pointsEarned,
    offRampBonus = offRampBonus,
    durationMins = durationMins,
    takeawayNote = takeawayNote,
    externalRecordId = externalRecordId,
    createdAt = createdAt,
    syncedToCloud = syncedToCloud
)
