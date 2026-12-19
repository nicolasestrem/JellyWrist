package com.example.jellywrist.di

import com.example.jellywrist.sync.PeriodicSyncArmer
import com.example.jellywrist.sync.SyncControl
import com.example.jellywrist.sync.SyncScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides JVM-fakeable sync ports backed by [SyncScheduler]. */
@Module
@InstallIn(SingletonComponent::class)
object ResetModule {

    @Provides
    @Singleton
    fun providePeriodicSyncArmer(syncScheduler: SyncScheduler): PeriodicSyncArmer =
        PeriodicSyncArmer(syncScheduler::schedulePeriodic)

    @Provides
    @Singleton
    fun provideSyncControl(syncScheduler: SyncScheduler): SyncControl = syncScheduler
}
