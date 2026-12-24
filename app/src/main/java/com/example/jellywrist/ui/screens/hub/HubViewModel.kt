package com.example.jellywrist.ui.screens.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackDao
import com.example.jellywrist.data.db.CollectionTrackStateCounts
import com.example.jellywrist.data.db.TrackDao
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.AuthRepository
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

/** Status summary for a pinned collection on Hub and Browse screens. */
@Immutable
sealed interface CollectionSyncStatus {
    @Immutable
    data class Ready(val ready: Int, val total: Int) : CollectionSyncStatus

    @Immutable
    data class Downloading(val done: Int, val total: Int) : CollectionSyncStatus

    @Immutable
    data object WaitingForWifi : CollectionSyncStatus

    @Immutable
    data object WaitingForCharger : CollectionSyncStatus

    @Immutable
    data object WaitingForSpace : CollectionSyncStatus

    @Immutable
    data class Errors(val count: Int) : CollectionSyncStatus

    @Immutable
    data class Queued(val done: Int, val total: Int) : CollectionSyncStatus
}

/** Global sync summary badge for the Hub Storage & Sync card. */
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
data class PinnedCollectionUi(
    val id: String,
    val name: String,
    val isLocalRandomMix: Boolean,
    val imageTag: String?,
    val status: CollectionSyncStatus,
)

@Immutable
data class HubUiState(
    /** `false` until the database has answered: an empty list does not mean "no music" yet. */
    val isLoaded: Boolean = false,
    val pinnedCollections: List<PinnedCollectionUi> = emptyList(),
    val randomMixActiveCount: Int? = null,
    val usedBytes: Long = 0L,
    val quotaBytes: Long = SyncSettings.DEFAULT_QUOTA_BYTES,
    val syncStatus: HubSyncStatus = HubSyncStatus.SYNCED,
    val baseUrl: String = "",
)

@HiltViewModel
class HubViewModel internal constructor(
    pinnedCollectionsFlow: Flow<List<CollectionEntity>>,
    stateCountsFlow: Flow<List<CollectionTrackStateCounts>>,
    settingsFlow: Flow<SyncSettings>,
    storedBytesFlow: Flow<Long>,
    syncStateFlow: Flow<SyncState>,
    syncBlockerFlow: Flow<String?>,
    isUnmeteredFlow: Flow<Boolean>,
    isChargingFlow: Flow<Boolean>,
    transferringFlow: Flow<Boolean>,
    private val baseUrlProvider: () -> String,
) : ViewModel() {

    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        collectionTrackDao: CollectionTrackDao,
        settingsRepository: SettingsRepository,
        trackDao: TrackDao,
        syncScheduler: SyncScheduler,
        networkAwareness: NetworkAwareness,
        authRepository: AuthRepository,
        trackDownloader: Provider<TrackDownloader>,
    ) : this(
        pinnedCollectionsFlow = libraryRepository.observePinnedCollections(),
        stateCountsFlow = collectionTrackDao.observeStateCounts(),
        settingsFlow = settingsRepository.settings,
        storedBytesFlow = trackDao.observeStoredBytes(),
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
        baseUrlProvider = { authRepository.currentSession()?.baseUrl.orEmpty() },
    )

    val uiState: StateFlow<HubUiState> = combine(
        pinnedCollectionsFlow,
        stateCountsFlow,
        settingsFlow,
        storedBytesFlow,
        combine(
            syncStateFlow,
            syncBlockerFlow,
            isUnmeteredFlow,
            isChargingFlow,
            transferringFlow,
        ) { syncState, blocker, unmetered, charging, transferring ->
            SyncConditions(syncState, blocker, unmetered, charging, transferring)
        },
    ) { pinned, stateCounts, settings, usedBytes, conditions ->
        val countsByCollection = stateCounts.associateBy { it.collectionId }
        val sortedPinned = pinned.sortedWith(
            compareBy<CollectionEntity> { it.localOnly }.thenBy { it.name.lowercase() },
        )
        val pinnedUi = sortedPinned.map { collection ->
            val counts = countsByCollection[collection.id]
            PinnedCollectionUi(
                id = collection.id,
                name = collection.name,
                isLocalRandomMix = collection.localOnly,
                imageTag = collection.imageTag,
                status = resolveCollectionStatus(
                    counts = counts,
                    fallbackTrackCount = collection.trackCount,
                    conditions = conditions,
                    settings = settings,
                ),
            )
        }
        val randomMix = pinned.firstOrNull { it.localOnly }
        val activeCounts = sortedPinned.mapNotNull { countsByCollection[it.id] }

        HubUiState(
            isLoaded = true,
            pinnedCollections = pinnedUi,
            randomMixActiveCount = randomMix?.trackCount,
            usedBytes = usedBytes,
            quotaBytes = settings.quotaBytes,
            syncStatus = resolveHubSyncStatus(activeCounts, conditions, settings),
            baseUrl = baseUrlProvider(),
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

    private fun resolveCollectionStatus(
        counts: CollectionTrackStateCounts?,
        fallbackTrackCount: Int,
        conditions: SyncConditions,
        settings: SyncSettings,
    ): CollectionSyncStatus {
        if (counts == null || counts.total == 0) {
            return CollectionSyncStatus.Queued(done = 0, total = fallbackTrackCount)
        }
        val done = counts.ready + counts.unsupported
        return when {
            counts.downloading > 0 || (conditions.syncState == SyncState.SYNCING && counts.toDownload > 0) ->
                CollectionSyncStatus.Downloading(done = done, total = counts.total)

            counts.error > 0 && counts.toDownload == 0 ->
                CollectionSyncStatus.Errors(counts.error)

            counts.pendingBudget > 0 && counts.toDownload == 0 ->
                CollectionSyncStatus.WaitingForSpace

            counts.toDownload > 0 -> when {
                conditions.blocker == SyncBlockers.METERED_CONFIRMATION_REQUIRED ||
                    (settings.unmeteredOnly && !conditions.isUnmetered) ->
                    CollectionSyncStatus.WaitingForWifi

                conditions.blocker == SyncBlockers.LOW_BATTERY_CONFIRMATION_REQUIRED ||
                    (settings.requiresCharging && !conditions.isCharging) ->
                    CollectionSyncStatus.WaitingForCharger

                else -> CollectionSyncStatus.Queued(done = done, total = counts.total)
            }

            else -> CollectionSyncStatus.Ready(ready = done, total = counts.total)
        }
    }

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
