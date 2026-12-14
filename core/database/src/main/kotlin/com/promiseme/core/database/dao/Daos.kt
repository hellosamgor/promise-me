package com.promiseme.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.promiseme.core.database.entity.LocalProofLogEntity
import com.promiseme.core.database.entity.MonitoredAppEntity
import com.promiseme.core.database.entity.PanicShieldEntity
import com.promiseme.core.database.entity.PersonalPactEntity
import com.promiseme.core.database.entity.SpiralEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoredAppDao {
    @Query("SELECT * FROM monitored_apps ORDER BY appLabel ASC")
    fun observeAll(): Flow<List<MonitoredAppEntity>>

    @Query("SELECT * FROM monitored_apps ORDER BY appLabel ASC")
    suspend fun getAll(): List<MonitoredAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: MonitoredAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<MonitoredAppEntity>)

    @Query("DELETE FROM monitored_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM monitored_apps")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(apps: List<MonitoredAppEntity>) {
        deleteAll()
        if (apps.isNotEmpty()) {
            upsertAll(apps)
        }
    }
}

@Dao
interface SpiralEventDao {
    @Query("SELECT * FROM spiral_events ORDER BY triggeredAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SpiralEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SpiralEventEntity): Long
}

@Dao
interface PersonalPactDao {
    @Query("SELECT * FROM personal_pact WHERE id = 1 LIMIT 1")
    fun observePact(): Flow<PersonalPactEntity?>

    @Query("SELECT * FROM personal_pact WHERE id = 1 LIMIT 1")
    suspend fun getPact(): PersonalPactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pact: PersonalPactEntity)
}

@Dao
interface PanicShieldDao {
    @Query("SELECT * FROM panic_shield WHERE id = 1 LIMIT 1")
    fun observeShield(): Flow<PanicShieldEntity?>

    @Query("SELECT * FROM panic_shield WHERE id = 1 LIMIT 1")
    suspend fun getShield(): PanicShieldEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(shield: PanicShieldEntity)
}

@Dao
interface LocalProofLogDao {
    @Query("SELECT * FROM local_proof_logs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<LocalProofLogEntity>>

    @Query("SELECT * FROM local_proof_logs WHERE createdAt BETWEEN :startMillis AND :endMillis ORDER BY createdAt DESC")
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<LocalProofLogEntity>>

    @Query("SELECT * FROM local_proof_logs WHERE createdAt BETWEEN :startMillis AND :endMillis ORDER BY createdAt DESC")
    suspend fun getBetween(startMillis: Long, endMillis: Long): List<LocalProofLogEntity>

    @Query("SELECT COUNT(*) FROM local_proof_logs WHERE habitType = :habitType AND createdAt BETWEEN :startMillis AND :endMillis")
    suspend fun countHabitBetween(habitType: String, startMillis: Long, endMillis: Long): Int

    @Query("SELECT COUNT(*) FROM local_proof_logs WHERE externalRecordId = :externalRecordId")
    suspend fun countByExternalRecordId(externalRecordId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: LocalProofLogEntity): Long
}
