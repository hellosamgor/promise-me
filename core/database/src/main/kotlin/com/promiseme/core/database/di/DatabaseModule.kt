package com.promiseme.core.database.di

import android.content.Context
import androidx.room.Room
import com.promiseme.core.database.PromiseMeDatabase
import com.promiseme.core.database.dao.LocalProofLogDao
import com.promiseme.core.database.dao.MonitoredAppDao
import com.promiseme.core.database.dao.PanicShieldDao
import com.promiseme.core.database.dao.PersonalPactDao
import com.promiseme.core.database.dao.SpiralEventDao
import com.promiseme.core.database.repository.LocalHabitRepository
import com.promiseme.core.database.repository.LocalMonitorRepository
import com.promiseme.core.database.repository.LocalPactRepository
import com.promiseme.core.model.repository.HabitRepository
import com.promiseme.core.model.repository.MonitorRepository
import com.promiseme.core.model.repository.PactRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PromiseMeDatabase =
        Room.databaseBuilder(
            context,
            PromiseMeDatabase::class.java,
            PromiseMeDatabase.DATABASE_NAME
        ).build()

    @Provides
    fun provideMonitoredAppDao(db: PromiseMeDatabase): MonitoredAppDao = db.monitoredAppDao()

    @Provides
    fun provideSpiralEventDao(db: PromiseMeDatabase): SpiralEventDao = db.spiralEventDao()

    @Provides
    fun providePersonalPactDao(db: PromiseMeDatabase): PersonalPactDao = db.personalPactDao()

    @Provides
    fun providePanicShieldDao(db: PromiseMeDatabase): PanicShieldDao = db.panicShieldDao()

    @Provides
    fun provideLocalProofLogDao(db: PromiseMeDatabase): LocalProofLogDao = db.localProofLogDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseRepositoryBindingsModule {

    @Binds
    @Singleton
    abstract fun bindMonitorRepository(impl: LocalMonitorRepository): MonitorRepository

    @Binds
    @Singleton
    abstract fun bindPactRepository(impl: LocalPactRepository): PactRepository

    @Binds
    @Singleton
    abstract fun bindHabitRepository(impl: LocalHabitRepository): HabitRepository
}
