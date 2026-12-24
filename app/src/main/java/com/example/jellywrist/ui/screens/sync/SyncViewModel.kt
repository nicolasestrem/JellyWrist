package com.example.jellywrist.ui.screens.sync

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.CollectionTrackDao
import com.example.jellywrist.data.db.TrackDao
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.data.storage.DeviceStorage
import com.example.jellywrist.download.DownloadProgress
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.network.NetworkAwareness
import com.example.jellywrist.sync.ConsentPrompt
import com.example.jellywrist.sync.KeepOnWatchCoordinator
import com.example.jellywrist.sync.SyncBlockers
import com.example.jellywrist.sync.SyncScheduler
import com.example.jellywrist.sync.SyncState
import com.example.jellywrist.ui.screens.hub.HubSyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SyncTrackUi(
    val id: String,
    val title: String,
    val subtitle: String?,
    val state: TrackState,
    val downloadedBytes: Long,
    val percent: Float,
)

@Immutable
data class SyncUiState(
    val usedBytes: Long = 0L,
    val quotaBytes: Long = SyncSettings.DEFAULT_QUOTA_BYTES,
    val availableDiskBytes: Long = 0L,
    val syncState: SyncState = SyncState.IDLE,
    val syncStatus: HubSyncStatus = HubSyncStatus.SYNCED,
    val activeTracks: List<SyncTrackUi> = emptyList(),
    val activeTotalCount: Int = 0,
    val overflowActiveCount: Int = 0,
    val waitingSpaceTracks: List<SyncTrackUi> = emptyList(),
    val waitingSpaceTotalCount: Int = 0,
    val errorTracks: List<SyncTrackUi> = emptyList(),
    val errorTotalCount: Int = 0,
    val consentPrompt: ConsentPrompt? = null,
)

@HiltViewModel
class SyncViewModel internal constructor(
    trackDao: TrackDao,
    collectionTrackDao: CollectionTrackDao,
    progressFlow: Flow<List<DownloadProgress>>,
    private val deviceStorage: DeviceStorage,
    settingsFlow: Flow<SyncSettings>,
    syncStateFlow: Flow<SyncState>,
    syncBlockerFlow: Flow<String?>,
    isUnmeteredFlow: Flow<Boolean>,
    isChargingFlow: Flow<Boolean>,
    private val keepOnWatch: KeepOnWatchCoordinator,
) : ViewModel() {

    @Inject
    constructor(
        trackDao: TrackDao,
        collectionTrackDao: CollectionTrackDao,
        trackDownloader: TrackDownloader,
        deviceStorage: DeviceStorage,
        settingsRepository: SettingsRepository,
        syncScheduler: SyncScheduler,
        networkAwareness: NetworkAwareness,
        keepOnWatch: KeepOnWatchCoordinator,
    ) : this(
        trackDao = trackDao,
        collectionTrackDao = collectionTrackDao,
        progressFlow = trackDownloader.observeProgress(),
        deviceStorage = deviceStorage,
        settingsFlow = settingsRepository.settings,
        syncStateFlow = syncScheduler.observeSyncState(),
        syncBlockerFlow = syncScheduler.observeSyncBlocker(),
        isUnmeteredFlow = networkAwareness.isUnmetered,
        isChargingFlow = networkAwareness.isCharging,
        keepOnWatch = keepOnWatch,
    )

    /**
     * Refreshes disk space ONLY on initialization, when stored bytes change, or when sync
     * transitions to IDLE / FAILED / PAUSED — never on download progress ticks.
     */
    @Suppress("OPT_IN_USAGE")
    private val availableDiskBytesFlow: Flow<Long> = combine(
        trackDao.observeStoredBytes().distinctUntilChanged(),
        syncStateFlow
            // Before distinctUntilChanged: the first real IDLE must not trigger a second read.
            .onStart { emit(SyncState.IDLE) }
            .distinctUntilChanged()
            .filter { it == SyncState.IDLE || it == SyncState.FAILED || it == SyncState.PAUSED },
    ) { stored, state -> stored to state }
        .mapLatest { deviceStorage.availableBytes() }
        .flowOn(Dispatchers.IO)

    private val trackBucketsFlow: Flow<TrackBuckets> = combine(
        collectionTrackDao.observePinnedByState(TrackState.DOWNLOADING),
        collectionTrackDao.observePinnedByState(TrackState.TO_DOWNLOAD),
        collectionTrackDao.observePinnedByState(TrackState.PENDING_BUDGET),
        collectionTrackDao.observePinnedByState(TrackState.ERROR),
    ) { downloading, toDownload, pendingBudget, error ->
        TrackBuckets(
            active = downloading + toDownload,
            pendingBudget = pendingBudget,
            error = error,
        )
    }

    private val storageAndConditionsFlow: Flow<StorageAndConditions> = combine(
        trackDao.observeStoredBytes(),
        availableDiskBytesFlow,
        settingsFlow,
        combine(syncStateFlow, syncBlockerFlow, isUnmeteredFlow, isChargingFlow) { state, blocker, unmetered, charging ->
            Conditions(state, blocker, unmetered, charging)
        },
    ) { usedBytes, availableDisk, settings, conditions ->
        StorageAndConditions(usedBytes, availableDisk, settings, conditions)
    }

    val uiState: StateFlow<SyncUiState> = combine(
        trackBucketsFlow,
        progressFlow,
        storageAndConditionsFlow,
        keepOnWatch.prompt,
    ) { buckets, progress, storageAndConditions, prompt ->
        val progressById = if (buckets.active.isEmpty()) {
            emptyMap()
        } else {
            progress.associateBy { it.trackId }
        }
        val visibleActive = buckets.active.take(MAX_SYNC_PREVIEW).map { track ->
            val dl = progressById[track.id]
            val downloaded = dl?.bytesDownloaded ?: track.downloadedBytes
            val percent = dl?.percent ?: if (track.sizeBytes > 0L) {
                (track.downloadedBytes.toFloat() / track.sizeBytes.toFloat()) * 100f
            } else {
                -1f
            }
            track.toSyncUi(downloadedBytes = downloaded, percent = percent)
        }
        val visibleWaiting = buckets.pendingBudget.take(MAX_BUCKET_PREVIEW).map { track ->
            track.toSyncUi(downloadedBytes = track.downloadedBytes, percent = -1f)
        }
        val visibleErrors = buckets.error.take(MAX_BUCKET_PREVIEW).map { track ->
            track.toSyncUi(downloadedBytes = track.downloadedBytes, percent = -1f)
        }

        val conditions = storageAndConditions.conditions
        val settings = storageAndConditions.settings

        SyncUiState(
            usedBytes = storageAndConditions.usedBytes,
            quotaBytes = settings.quotaBytes,
            availableDiskBytes = storageAndConditions.availableDiskBytes,
            syncState = conditions.syncState,
            syncStatus = resolveSyncStatus(
                buckets = buckets,
                conditions = conditions,
                settings = settings,
                transferring = progress.any { it.state == TrackState.DOWNLOADING },
            ),
            activeTracks = visibleActive,
            activeTotalCount = buckets.active.size,
            overflowActiveCount = (buckets.active.size - visibleActive.size).coerceAtLeast(0),
            waitingSpaceTracks = visibleWaiting,
            waitingSpaceTotalCount = buckets.pendingBudget.size,
            errorTracks = visibleErrors,
            errorTotalCount = buckets.error.size,
            consentPrompt = prompt,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncUiState())

    fun syncNow() {
        viewModelScope.launch {
            keepOnWatch.request()
        }
    }

    fun confirmConsent() {
        viewModelScope.launch {
            keepOnWatch.confirm()
        }
    }

    fun dismissConsent() {
        keepOnWatch.dismiss()
    }

    private fun resolveSyncStatus(
        buckets: TrackBuckets,
        conditions: Conditions,
        settings: SyncSettings,
        /** Live state from the download engine: Room keeps DOWNLOADING on a paused track. */
        transferring: Boolean,
    ): HubSyncStatus = when (conditions.syncState) {
        SyncState.SYNCING -> HubSyncStatus.SYNCING
        SyncState.PAUSED -> HubSyncStatus.PAUSED
        SyncState.FAILED -> HubSyncStatus.FAILED
        SyncState.QUEUED -> when (conditions.blocker) {
            SyncBlockers.METERED_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_WIFI
            SyncBlockers.LOW_BATTERY_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_CHARGER
            else -> if (transferring) HubSyncStatus.SYNCING else HubSyncStatus.QUEUED
        }
        SyncState.IDLE -> when {
            conditions.blocker == SyncBlockers.METERED_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_WIFI
            conditions.blocker == SyncBlockers.LOW_BATTERY_CONFIRMATION_REQUIRED -> HubSyncStatus.WAITING_CHARGER
            transferring -> HubSyncStatus.SYNCING
            buckets.pendingBudget.isNotEmpty() -> HubSyncStatus.WAITING_SPACE
            buckets.active.isNotEmpty() && settings.unmeteredOnly && !conditions.isUnmetered ->
                HubSyncStatus.WAITING_WIFI
            buckets.active.isNotEmpty() && settings.requiresCharging && !conditions.isCharging ->
                HubSyncStatus.WAITING_CHARGER
            buckets.active.isNotEmpty() -> HubSyncStatus.QUEUED
            else -> HubSyncStatus.SYNCED
        }
    }

    private fun TrackEntity.toSyncUi(downloadedBytes: Long, percent: Float): SyncTrackUi =
        SyncTrackUi(
            id = id,
            title = title,
            subtitle = when {
                artist != null && album != null -> "$artist — $album"
                artist != null -> artist
                album != null -> album
                else -> null
            },
            state = state,
            downloadedBytes = downloadedBytes,
            percent = percent,
        )

    private data class TrackBuckets(
        val active: List<TrackEntity>,
        val pendingBudget: List<TrackEntity>,
        val error: List<TrackEntity>,
    )

    private data class Conditions(
        val syncState: SyncState,
        val blocker: String?,
        val isUnmetered: Boolean,
        val isCharging: Boolean,
    )

    private data class StorageAndConditions(
        val usedBytes: Long,
        val availableDiskBytes: Long,
        val settings: SyncSettings,
        val conditions: Conditions,
    )

    companion object {
        const val MAX_SYNC_PREVIEW = 15
        const val MAX_BUCKET_PREVIEW = 5
    }
}
