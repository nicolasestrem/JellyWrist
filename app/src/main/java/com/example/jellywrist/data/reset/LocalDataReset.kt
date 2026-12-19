package com.example.jellywrist.data.reset

import com.example.jellywrist.data.db.AccountDao
import com.example.jellywrist.data.db.CollectionDao
import com.example.jellywrist.data.db.CollectionTrackDao
import com.example.jellywrist.data.db.ServerDao
import com.example.jellywrist.data.db.SyncLogDao
import com.example.jellywrist.data.db.TrackDao
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.playback.QueueStore
import com.example.jellywrist.sync.SyncScheduler
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full erasure of the watch's local state on sign-out (PLAN.md §8 task 13).
 */
@Singleton
class LocalDataReset internal constructor(
    private val cancelAllSyncWork: () -> Unit,
    private val trackDao: TrackDao,
    private val trackDownloader: TrackDownloader,
    private val collectionTrackDao: CollectionTrackDao,
    private val collectionDao: CollectionDao,
    private val syncLogDao: SyncLogDao,
    private val accountDao: AccountDao,
    private val serverDao: ServerDao,
    private val clearPlaybackQueue: suspend () -> Unit,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
) {

    @Inject
    constructor(
        syncScheduler: SyncScheduler,
        trackDao: TrackDao,
        trackDownloader: TrackDownloader,
        collectionTrackDao: CollectionTrackDao,
        collectionDao: CollectionDao,
        syncLogDao: SyncLogDao,
        accountDao: AccountDao,
        serverDao: ServerDao,
        queueStore: QueueStore,
        settingsRepository: SettingsRepository,
        authRepository: AuthRepository,
    ) : this(
        cancelAllSyncWork = syncScheduler::cancelAll,
        trackDao = trackDao,
        trackDownloader = trackDownloader,
        collectionTrackDao = collectionTrackDao,
        collectionDao = collectionDao,
        syncLogDao = syncLogDao,
        accountDao = accountDao,
        serverDao = serverDao,
        clearPlaybackQueue = queueStore::clear,
        settingsRepository = settingsRepository,
        authRepository = authRepository,
    )

    /**
     * Factory reset: [purge] plus settings and the encrypted session token.
     *
     * The token goes **first** as a safety guarantee: [purge] touches WorkManager, Media3's
     * `DownloadManager`, Room tables, and the playback queue. `SettingsViewModel.signOut`
     * navigates back to onboarding from `finally` regardless, so erasing the token first
     * guarantees credentials never survive an interrupted purge.
     */
    suspend fun factoryReset() {
        authRepository.signOut()
        purge()
        settingsRepository.clear()
    }

    /**
     * Erases scheduled jobs, downloaded bytes, Room catalog, sync log, and persisted playback queue.
     *
     * Order matters: downloads go first (`DownloadManager` references track ids), then tables.
     */
    private suspend fun purge() {
        cancelAllSyncWork()
        val allTrackIds = trackDao.observeAll().first().map { it.id }
        if (allTrackIds.isNotEmpty()) trackDownloader.remove(allTrackIds)
        collectionTrackDao.clear()
        trackDao.clear()
        collectionDao.clear()
        syncLogDao.clear()
        accountDao.clear()
        serverDao.clear()
        clearPlaybackQueue()
    }
}
