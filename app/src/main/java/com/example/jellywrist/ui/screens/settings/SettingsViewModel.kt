package com.example.jellywrist.ui.screens.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.companion.CompanionSetupCoordinator
import com.example.jellywrist.data.db.ServerDao
import com.example.jellywrist.data.db.ServerEntity
import com.example.jellywrist.data.db.SyncLogDao
import com.example.jellywrist.data.db.SyncLogEntity
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.data.db.TrackDao
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.reset.LocalDataReset
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.data.storage.DeviceStorage
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val settings: SyncSettings = SyncSettings.DEFAULT,
    val usedBytes: Long = 0L,
    val availableDiskBytes: Long = 0L,
    val totalDiskBytes: Long = 0L,
    val serverName: String? = null,
    val userName: String? = null,
    val syncLog: List<SyncLogEntry> = emptyList(),
    val signingOut: Boolean = false,
)

@Immutable
data class SyncLogEntry(
    val id: Long,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long?,
    val added: Int,
    val removed: Int,
    val failed: Int,
    val deferredForBudget: Int,
    val outcome: SyncOutcome,
    val message: String?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel internal constructor(
    private val settingsRepository: SettingsRepository,
    private val deviceStorage: DeviceStorage,
    private val trackDownloader: TrackDownloader,
    storedBytesFlow: Flow<Long>,
    syncLogFlow: Flow<List<SyncLogEntity>>,
    serverFlow: Flow<ServerEntity?>,
    private val userNameProvider: () -> String?,
    private val schedulePeriodicAction: suspend () -> Unit,
    private val factoryResetAction: suspend () -> Unit,
) : ViewModel() {

    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        deviceStorage: DeviceStorage,
        trackDownloader: TrackDownloader,
        trackDao: TrackDao,
        syncLogDao: SyncLogDao,
        serverDao: ServerDao,
        authRepository: AuthRepository,
        syncScheduler: SyncScheduler,
        localDataReset: LocalDataReset,
        companionSetupCoordinator: CompanionSetupCoordinator,
    ) : this(
        settingsRepository = settingsRepository,
        deviceStorage = deviceStorage,
        trackDownloader = trackDownloader,
        storedBytesFlow = trackDao.observeStoredBytes(),
        syncLogFlow = syncLogDao.observeRecent(limit = MAX_LOG_ENTRIES),
        serverFlow = serverDao.observeCurrent(),
        userNameProvider = { authRepository.currentSession()?.userName },
        schedulePeriodicAction = { syncScheduler.schedulePeriodic() },
        factoryResetAction = {
            companionSetupCoordinator.reset { localDataReset.factoryReset() }
        },
    )

    private val _signingOut = MutableStateFlow(false)

    private val storageMetricsFlow: Flow<StorageMetrics> = storedBytesFlow
        .distinctUntilChanged()
        .onStart { emit(0L) }
        .mapLatest { stored ->
            val downloaderUsed = runCatching { trackDownloader.usedBytes() }.getOrDefault(stored)
            StorageMetrics(
                usedBytes = maxOf(downloaderUsed, stored),
                availableDiskBytes = deviceStorage.availableBytes(),
                totalDiskBytes = deviceStorage.totalBytes(),
            )
        }
        .flowOn(Dispatchers.IO)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        storageMetricsFlow,
        syncLogFlow,
        serverFlow,
        _signingOut,
    ) { settings, metrics, logEntities, server, signingOut ->
        SettingsUiState(
            settings = settings,
            usedBytes = metrics.usedBytes,
            availableDiskBytes = metrics.availableDiskBytes,
            totalDiskBytes = metrics.totalDiskBytes,
            serverName = server?.name,
            userName = userNameProvider(),
            syncLog = logEntities.take(MAX_LOG_ENTRIES).map { it.toUi() },
            signingOut = signingOut,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(),
    )

    fun setQuotaBytes(bytes: Long) = viewModelScope.launch {
        val minQuota = MIN_QUOTA_BYTES
        val maxQuota = (deviceStorage.availableBytes() + uiState.value.usedBytes).coerceAtLeast(minQuota)
        val clamped = bytes.coerceIn(minQuota, maxQuota)
        settingsRepository.setQuotaBytes(clamped)
    }

    fun setRequiresCharging(required: Boolean) = viewModelScope.launch {
        settingsRepository.setRequiresCharging(required)
        schedulePeriodicAction()
    }

    fun setUnmeteredOnly(unmetered: Boolean) = viewModelScope.launch {
        settingsRepository.setUnmeteredOnly(unmetered)
        schedulePeriodicAction()
    }

    fun cyclePeriodicity() = viewModelScope.launch {
        val current = uiState.value.settings.periodicityHours
        val currentIndex = PERIODICITY_STEPS.indexOfFirst { it >= current }
            .let { if (it < 0) PERIODICITY_STEPS.lastIndex else it }
        val next = PERIODICITY_STEPS[(currentIndex + 1) % PERIODICITY_STEPS.size]
        settingsRepository.setPeriodicityHours(next)
        schedulePeriodicAction()
    }

    fun signOut(onComplete: () -> Unit) {
        viewModelScope.launch {
            _signingOut.value = true
            try {
                withContext(NonCancellable) {
                    factoryResetAction()
                }
            } finally {
                _signingOut.value = false
                onComplete()
            }
        }
    }

    private data class StorageMetrics(
        val usedBytes: Long,
        val availableDiskBytes: Long,
        val totalDiskBytes: Long,
    )

    companion object {
        const val MAX_LOG_ENTRIES = 10
        const val MIN_QUOTA_BYTES = 512L * 1024L * 1024L
        const val QUOTA_STEP_BYTES = 1_073_741_824L
        val PERIODICITY_STEPS: List<Int> = listOf(6, 12, 24, 48, 168)
    }
}

private fun SyncLogEntity.toUi() = SyncLogEntry(
    id = id,
    startedAtEpochMs = startedAtEpochMs,
    finishedAtEpochMs = finishedAtEpochMs,
    added = added,
    removed = removed,
    failed = failed,
    deferredForBudget = deferredForBudget,
    outcome = outcome,
    message = message,
)
