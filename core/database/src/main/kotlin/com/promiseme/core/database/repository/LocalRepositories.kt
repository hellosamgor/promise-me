package com.promiseme.core.database.repository

import com.promiseme.core.database.dao.LocalProofLogDao
import com.promiseme.core.database.dao.MonitoredAppDao
import com.promiseme.core.database.dao.PanicShieldDao
import com.promiseme.core.database.dao.PersonalPactDao
import com.promiseme.core.database.dao.SpiralEventDao
import com.promiseme.core.database.entity.PanicShieldEntity
import com.promiseme.core.database.entity.toEntity
import com.promiseme.core.database.entity.toModel
import com.promiseme.core.model.HabitType
import com.promiseme.core.model.MonitoredApp
import com.promiseme.core.model.PanicShield
import com.promiseme.core.model.PersonalPact
import com.promiseme.core.model.ProofLog
import com.promiseme.core.model.SpiralEvent
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.PactRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalMonitorRepository @Inject constructor(
    private val monitoredAppDao: MonitoredAppDao,
    private val spiralEventDao: SpiralEventDao,
    private val panicShieldDao: PanicShieldDao
) : MonitorRepository {

    override fun observeMonitoredApps(): Flow<List<MonitoredApp>> =
        monitoredAppDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override suspend fun getMonitoredApps(): List<MonitoredApp> =
        monitoredAppDao.getAll().map { it.toModel() }

    override suspend fun saveMonitoredApps(apps: List<MonitoredApp>) {
        monitoredAppDao.replaceAll(apps.map { it.toEntity() })
    }

    override suspend fun upsertMonitoredApp(app: MonitoredApp) {
        monitoredAppDao.upsert(app.toEntity())
    }

    override suspend fun deleteMonitoredApp(packageName: String) {
        monitoredAppDao.deleteByPackage(packageName)
    }

    override fun observePanicShield(): Flow<PanicShield> =
        panicShieldDao.observeShield().map { it?.toModel() ?: PanicShield() }

    override suspend fun getPanicShield(): PanicShield =
        panicShieldDao.getShield()?.toModel() ?: PanicShield()

    override suspend fun activatePanicShield(durationMins: Int, nowMillis: Long) {
        val expiresAt = nowMillis + durationMins * 60L * 1000L
        panicShieldDao.upsert(
            PanicShieldEntity(
                id = 1,
                isActive = true,
                expiresAt = expiresAt,
                durationMins = durationMins
            )
        )
    }

    override suspend fun deactivatePanicShield() {
        panicShieldDao.upsert(
            PanicShieldEntity(
                id = 1,
                isActive = false,
                expiresAt = 0L,
                durationMins = 0
            )
        )
    }

    override fun observeRecentSpiralEvents(limit: Int): Flow<List<SpiralEvent>> =
        spiralEventDao.observeRecent(limit).map { entities -> entities.map { it.toModel() } }

    override suspend fun logSpiralEvent(event: SpiralEvent): Long =
        spiralEventDao.insert(event.toEntity())
}

@Singleton
class LocalPactRepository @Inject constructor(
    private val personalPactDao: PersonalPactDao
) : PactRepository {

    override fun observePersonalPact(): Flow<PersonalPact?> =
        personalPactDao.observePact().map { it?.toModel() }

    override suspend fun getPersonalPact(): PersonalPact? =
        personalPactDao.getPact()?.toModel()

    override suspend fun savePersonalPact(pact: PersonalPact) {
        personalPactDao.upsert(pact.toEntity())
    }
}

@Singleton
class LocalHabitRepository @Inject constructor(
    private val localProofLogDao: LocalProofLogDao
) : HabitRepository {

    override fun observeProofLogs(): Flow<List<ProofLog>> =
        localProofLogDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observeTodayProofLogs(
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): Flow<List<ProofLog>> =
        localProofLogDao.observeBetween(startOfDayMillis, endOfDayMillis)
            .map { entities -> entities.map { it.toModel() } }

    override suspend fun getTodayProofLogs(
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): List<ProofLog> =
        localProofLogDao.getBetween(startOfDayMillis, endOfDayMillis).map { it.toModel() }

    override suspend fun getCountForHabitToday(
        habitType: HabitType,
        startOfDayMillis: Long,
        endOfDayMillis: Long
    ): Int =
        localProofLogDao.countHabitBetween(habitType.storageKey, startOfDayMillis, endOfDayMillis)

    override suspend fun hasExternalRecord(externalRecordId: String): Boolean =
        localProofLogDao.countByExternalRecordId(externalRecordId) > 0

    override suspend fun insertProofLog(log: ProofLog): Long =
        localProofLogDao.insert(log.toEntity())
}
