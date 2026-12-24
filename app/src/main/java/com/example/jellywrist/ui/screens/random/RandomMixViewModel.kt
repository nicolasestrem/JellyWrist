package com.example.jellywrist.ui.screens.random

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.sync.ConsentPrompt
import com.example.jellywrist.sync.KeepOnWatchCoordinator
import com.example.jellywrist.ui.error.ErrorMapper
import com.example.jellywrist.ui.error.UiError
import com.example.jellywrist.util.SyncTrace
import com.google.android.horologist.networks.status.NetworkRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class RandomTrackPreviewUi(
    val id: String,
    val title: String,
    val artist: String?,
    val imageTag: String?,
    val state: TrackState,
)

@Immutable
data class RandomMixUiState(
    val selectedCount: Int = SyncSettings.DEFAULT_RANDOM_MIX_COUNT,
    val hasActiveMix: Boolean = false,
    val activeTrackCount: Int = 0,
    val estimatedBytes: Long = 0L,
    val readyCount: Int = 0,
    val previewTracks: List<RandomTrackPreviewUi> = emptyList(),
    val totalTrackCount: Int = 0,
    val isSyncingMix: Boolean = false,
    val consentPrompt: ConsentPrompt? = null,
    val error: UiError? = null,
    val emptyServerResult: Boolean = false,
    val baseUrl: String = "",
)

@HiltViewModel
class RandomMixViewModel internal constructor(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val keepOnWatch: KeepOnWatchCoordinator,
    private val isNetworkConnected: () -> Boolean,
) : ViewModel() {

    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        settingsRepository: SettingsRepository,
        authRepository: AuthRepository,
        keepOnWatch: KeepOnWatchCoordinator,
        networkRepository: NetworkRepository,
    ) : this(
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        authRepository = authRepository,
        keepOnWatch = keepOnWatch,
        isNetworkConnected = { networkRepository.networkStatus.value.activeNetwork != null },
    )

    private val _isSyncingMix = MutableStateFlow(false)
    private val _error = MutableStateFlow<UiError?>(null)
    private val _emptyServerResult = MutableStateFlow(false)
    private val _baseUrl = MutableStateFlow(authRepository.currentSession()?.baseUrl.orEmpty())

    val uiState: StateFlow<RandomMixUiState> = combine(
        settingsRepository.settings,
        libraryRepository.observeCollection(LibraryRepository.RANDOM_COLLECTION_ID),
        libraryRepository.observeTracks(LibraryRepository.RANDOM_COLLECTION_ID),
        keepOnWatch.prompt,
        combine(_isSyncingMix, _error, _emptyServerResult, _baseUrl) { busy, err, empty, baseUrl ->
            TransientUi(busy, err, empty, baseUrl)
        },
    ) { settings, collection, tracks, prompt, transient ->
        val hasActive = collection != null && collection.pinned
        val preview = tracks.take(MAX_PREVIEW_TRACKS).map { track ->
            RandomTrackPreviewUi(
                id = track.id,
                title = track.title,
                artist = track.artist,
                imageTag = track.imageTag,
                state = track.state,
            )
        }
        RandomMixUiState(
            selectedCount = settings.randomMixCount.coerceIn(
                LibraryRepository.RANDOM_MIN_COUNT,
                LibraryRepository.RANDOM_MAX_COUNT,
            ),
            hasActiveMix = hasActive,
            activeTrackCount = if (hasActive) {
                tracks.size.takeIf { it > 0 } ?: collection.trackCount
            } else {
                0
            },
            estimatedBytes = if (hasActive) collection.estimatedBytes else 0L,
            readyCount = tracks.count { it.state == TrackState.READY },
            previewTracks = preview,
            totalTrackCount = tracks.size,
            isSyncingMix = transient.isSyncingMix,
            consentPrompt = prompt,
            error = transient.error,
            emptyServerResult = transient.emptyServerResult,
            baseUrl = transient.baseUrl,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RandomMixUiState())

    fun selectCount(count: Int) {
        val clamped = count.coerceIn(
            LibraryRepository.RANDOM_MIN_COUNT,
            LibraryRepository.RANDOM_MAX_COUNT,
        )
        viewModelScope.launch {
            settingsRepository.setRandomMixCount(clamped)
        }
    }

    fun syncMix() {
        if (_isSyncingMix.value) return
        val targetCount = uiState.value.selectedCount.coerceIn(
            LibraryRepository.RANDOM_MIN_COUNT,
            LibraryRepository.RANDOM_MAX_COUNT,
        )
        _error.value = null
        _emptyServerResult.value = false
        _baseUrl.value = authRepository.currentSession()?.baseUrl.orEmpty()
        viewModelScope.launch {
            keepOnWatch.request {
                performSyncRandomSongs(targetCount)
            }
        }
    }

    fun confirmConsent() {
        viewModelScope.launch { keepOnWatch.confirm() }
    }

    fun dismissConsent() {
        keepOnWatch.dismiss()
    }

    fun removeMix() {
        viewModelScope.launch {
            _error.value = null
            _emptyServerResult.value = false
            libraryRepository.removeRandomMix()
        }
    }

    /**
     * The authorized work behind "Sync mix": draw [targetCount] tracks into Room, then report
     * whether a sync must follow.
     *
     * Returns `false` — scheduling nothing — when the draw failed (the classified error is
     * surfaced through [RandomMixUiState.error]) or when the server returned no tracks (an
     * empty result is not an error: [RandomMixUiState.emptyServerResult] explains it and the
     * repository guard leaves any previous mix untouched), because in both cases nothing was
     * drawn for the sync to download. Only a draw that kept tracks returns `true` and lets
     * [KeepOnWatchCoordinator] request [com.example.jellywrist.sync.SyncControl.syncNow].
     */
    private suspend fun performSyncRandomSongs(targetCount: Int): Boolean {
        _isSyncingMix.value = true
        try {
            return libraryRepository.syncRandomSongs(targetCount).fold(
                onSuccess = { picked ->
                    _emptyServerResult.value = (picked == 0)
                    _error.value = null
                    picked > 0
                },
                onFailure = { throwable ->
                    if (throwable is CancellationException) throw throwable
                    SyncTrace.w("server request failed", throwable)
                    _error.value = ErrorMapper.map(throwable, isNetworkConnected())
                    false
                },
            )
        } finally {
            _isSyncingMix.value = false
        }
    }

    private data class TransientUi(
        val isSyncingMix: Boolean,
        val error: UiError?,
        val emptyServerResult: Boolean,
        val baseUrl: String,
    )

    companion object {
        const val MAX_PREVIEW_TRACKS = 10
    }
}
