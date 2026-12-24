package com.example.jellywrist.ui.screens.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackDao
import com.example.jellywrist.data.db.CollectionTrackStateCounts
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.network.NetworkAwareness
import com.example.jellywrist.sync.SyncBlockers
import com.example.jellywrist.sync.SyncScheduler
import com.example.jellywrist.sync.SyncState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** Global sync summary of the home and sync screens. */
enum class HubSyncStatus {
    SYNCED,
    SYNCING,
    QUEUED,
    PAUSED,
    FAILED,
    WAITING_WIFI,
    WAITING_CHARGER,
    WAITING_SPACE,
}

@Immutable
data class HubUiState(
    /** `false` until the database has answered: no music does not mean "none" yet. */
    val isLoaded: Boolean = false,
    /** Whether at least one collection is kept on the watch. */
    val hasMusicOnWatch: Boolean = false,
    val syncStatus: HubSyncStatus = HubSyncStatus.SYNCED,
)

@HiltViewModel
class HubViewModel internal constructor(
    pinnedCollectionsFlow: Flow<List<CollectionEntity>>,
    stateCountsFlow: Flow<List<CollectionTrackStateCounts>>,
    settingsFlow: Flow<SyncSettings>,
    syncStateFlow: Flow<SyncState>,
    syncBlockerFlow: Flow<String?>,
    isUnmeteredFlow: Flow<Boolean>,
    isChargingFlow: Flow<Boolean>,
    transferringFlow: Flow<Boolean>,
) : ViewModel() {

    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        collectionTrackDao: CollectionTrackDao,
        settingsRepository: SettingsRepository,
        syncScheduler: SyncScheduler,
        networkAwareness: NetworkAwareness,
        trackDownloader: Provider<TrackDownloader>,
    ) : this(
        pinnedCollectionsFlow = libraryRepository.observePinnedCollections(),
        stateCountsFlow = collectionTrackDao.observeStateCounts(),
        settingsFlow = settingsRepository.settings,
        syncStateFlow = syncScheduler.observeSyncState(),
        syncBlockerFlow = syncScheduler.observeSyncBlocker(),
        isUnmeteredFlow = networkAwareness.isUnmetered,
        isChargingFlow = networkAwareness.isCharging,
        // [Provider] + flowOn: this is the first screen, and building the downloader pulls in
        // Media3's DownloadManager and SimpleCache, which must not happen on the main thread.
        transferringFlow = flow { emitAll(trackDownloader.get().observeProgress()) }
            .map { progress -> progress.any { it.state == TrackState.DOWNLOADING } }
            .onStart { emit(false) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO),
    )

    val uiState: StateFlow<HubUiState> = combine(
        pinnedCollectionsFlow,
        stateCountsFlow,
        settingsFlow,
        combine(
            syncStateFlow,
            syncBlockerFlow,
            isUnmeteredFlow,
            isChargingFlow,
            transferringFlow,
        ) { syncState, blocker, unmetered, charging, transferring ->
            SyncConditions(syncState, blocker, unmetered, charging, transferring)
        },
    ) { pinned, stateCounts, settings, conditions ->
        val countsByCollection = stateCounts.associateBy { it.collectionId }
        HubUiState(
            isLoaded = true,
            hasMusicOnWatch = pinned.isNotEmpty(),
            syncStatus = resolveHubSyncStatus(
                pinnedCounts = pinned.mapNotNull { countsByCollection[it.id] },
                conditions = conditions,
                settings = settings,
            ),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HubUiState())

    private data class SyncConditions(
        val syncState: SyncState,
        val blocker: String?,
        val isUnmetered: Boolean,
        val isCharging: Boolean,
        /** Live state from the download engine: Room keeps DOWNLOADING on a paused track. */
        val transferring: Boolean,
    )

    private fun resolveHubSyncStatus(
        pinnedCounts: List<CollectionTrackStateCounts>,
        conditions: SyncConditions,
        settings: SyncSettings,
    ): HubSyncStatus {
        val outstanding = pinnedCounts.any { it.toDownload > 0 || it.downloading > 0 }
        return when (conditions.syncState) {
            SyncState.SYNCING -> HubSyncStatus.SYNCING
            SyncState.PAUSED -> HubSyncStatus.PAUSED
            SyncState.FAILED -> HubSyncStatus.FAILED
            SyncState.QUEUED -> when (conditions.blocker) {
                SyncBlockers.METERED_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_WIFI
                SyncBlockers.LOW_BATTERY_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_CHARGER
                else -> if (conditions.transferring) HubSyncStatus.SYNCING else HubSyncStatus.QUEUED
            }
            SyncState.IDLE -> when {
                conditions.blocker == SyncBlockers.METERED_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_WIFI
                conditions.blocker == SyncBlockers.LOW_BATTERY_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_CHARGER
                conditions.transferring -> HubSyncStatus.SYNCING
                pinnedCounts.any { it.pendingBudget > 0 } -> HubSyncStatus.WAITING_SPACE
                outstanding && settings.unmeteredOnly && !conditions.isUnmetered ->
                    HubSyncStatus.WAITING_WIFI
                outstanding && settings.requiresCharging && !conditions.isCharging ->
                    HubSyncStatus.WAITING_CHARGER
                outstanding -> HubSyncStatus.QUEUED
                else -> HubSyncStatus.SYNCED
            }
        }
    }
}
