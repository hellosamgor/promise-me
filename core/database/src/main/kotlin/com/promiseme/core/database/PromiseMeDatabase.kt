package com.promiseme.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.promiseme.core.database.dao.LocalProofLogDao
import com.promiseme.core.database.dao.MonitoredAppDao
import com.promiseme.core.database.dao.PanicShieldDao
import com.promiseme.core.database.dao.PersonalPactDao
import com.promiseme.core.database.dao.SpiralEventDao
import com.promiseme.core.database.entity.LocalProofLogEntity
import com.promiseme.core.database.entity.MonitoredAppEntity
import com.promiseme.core.database.entity.PanicShieldEntity
import com.promiseme.core.database.entity.PersonalPactEntity
import com.promiseme.core.database.entity.SpiralEventEntity

@Database(
    entities = [
        MonitoredAppEntity::class,
        SpiralEventEntity::class,
        PersonalPactEntity::class,
        PanicShieldEntity::class,
        LocalProofLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PromiseMeDatabase : RoomDatabase() {
    abstract fun monitoredAppDao(): MonitoredAppDao
    abstract fun spiralEventDao(): SpiralEventDao
    abstract fun personalPactDao(): PersonalPactDao
    abstract fun panicShieldDao(): PanicShieldDao
    abstract fun localProofLogDao(): LocalProofLogDao

    companion object {
        const val DATABASE_NAME = "promise_me_local.db"
    }
}
