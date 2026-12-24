package com.example.jellywrist.ui.screens.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.sync.ConsentPrompt
import com.example.jellywrist.sync.KeepOnWatchCoordinator
import com.example.jellywrist.ui.error.ErrorMapper
import com.example.jellywrist.ui.error.UiError
import com.example.jellywrist.ui.nav.JellyRoutes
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
data class TrackRowUi(
    val id: String,
    val title: String,
    val artist: String?,
    val durationMs: Long,
    val state: TrackState,
    val fullIndex: Int,
)

@Immutable
data class CollectionDetailUiState(
    val collectionName: String = "",
    val isLocalRandomMix: Boolean = false,
    /** Off for an album, where the same artist would repeat under every song. */
    val showTrackArtists: Boolean = false,
    val heroTrackId: String? = null,
    val heroImageTag: String? = null,
    val pinned: Boolean = false,
    val estimatedBytes: Long = 0L,
    val totalTrackCount: Int = 0,
    val readyCount: Int = 0,
    val unsupportedCount: Int = 0,
    val visibleTracks: List<TrackRowUi> = emptyList(),
    val remainingTrackCount: Int = 0,
    val consentPrompt: ConsentPrompt? = null,
    val error: UiError? = null,
    val isRefreshing: Boolean = false,
    val baseUrl: String = "",
)

@HiltViewModel
class CollectionDetailViewModel internal constructor(
    val collectionId: String,
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    private val keepOnWatch: KeepOnWatchCoordinator,
    private val isNetworkConnected: () -> Boolean,
    refreshOnInit: Boolean = true,
) : ViewModel() {

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        libraryRepository: LibraryRepository,
        authRepository: AuthRepository,
        keepOnWatch: KeepOnWatchCoordinator,
        networkRepository: NetworkRepository,
    ) : this(
        collectionId = savedStateHandle[JellyRoutes.ARG_COLLECTION_ID]
            ?: error("collectionId required"),
        libraryRepository = libraryRepository,
        authRepository = authRepository,
        keepOnWatch = keepOnWatch,
        isNetworkConnected = { networkRepository.networkStatus.value.activeNetwork != null },
        refreshOnInit = true,
    )

    private val _visibleLimit = MutableStateFlow(VISIBLE_TRACKS_PAGE_SIZE)
    private val _error = MutableStateFlow<UiError?>(null)
    private val _isRefreshing = MutableStateFlow(false)
    private val _baseUrl = MutableStateFlow(authRepository.currentSession()?.baseUrl.orEmpty())

    val uiState: StateFlow<CollectionDetailUiState> = combine(
        libraryRepository.observeCollection(collectionId),
        libraryRepository.observeTracks(collectionId),
        keepOnWatch.prompt,
        _visibleLimit,
        combine(_error, _isRefreshing, _baseUrl) { error, refreshing, baseUrl ->
            Triple(error, refreshing, baseUrl)
        },
    ) { collection, tracks, prompt, limit, (error, refreshing, baseUrl) ->
        val visible = tracks.take(limit).mapIndexed { index, track ->
            TrackRowUi(
                id = track.id,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                state = track.state,
                fullIndex = index,
            )
        }
        // The ID and the tag must come from the same item, or the server has no image to send.
        val heroTrack = tracks.firstOrNull { it.imageTag != null }
        val computedBytes = collection?.estimatedBytes?.takeIf { it > 0L }
            ?: tracks.sumOf { it.sizeBytes }

        CollectionDetailUiState(
            collectionName = collection?.name.orEmpty(),
            isLocalRandomMix = collection?.localOnly == true,
            showTrackArtists = collection != null && collection.type != CollectionType.ALBUM,
            heroTrackId = heroTrack?.id ?: collection?.id,
            heroImageTag = heroTrack?.imageTag ?: collection?.imageTag,
            pinned = collection?.pinned == true,
            estimatedBytes = computedBytes,
            totalTrackCount = tracks.size,
            readyCount = tracks.count { it.state == TrackState.READY },
            unsupportedCount = tracks.count { it.state == TrackState.UNSUPPORTED },
            visibleTracks = visible,
            remainingTrackCount = (tracks.size - visible.size).coerceAtLeast(0),
            consentPrompt = prompt,
            error = error,
            isRefreshing = refreshing,
            baseUrl = baseUrl,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionDetailUiState())

    init {
        if (refreshOnInit) {
            refresh()
        }
    }

    fun togglePinned() {
        val currentlyPinned = uiState.value.pinned
        viewModelScope.launch {
            if (currentlyPinned) {
                libraryRepository.setPinned(collectionId, false)
            } else {
                keepOnWatch.request {
                    libraryRepository.setPinned(collectionId, true)
                    true
                }
            }
        }
    }

    fun confirmConsent() {
        viewModelScope.launch { keepOnWatch.confirm() }
    }

    fun dismissConsent() {
        keepOnWatch.dismiss()
    }

    fun refresh() {
        viewModelScope.launch {
            _baseUrl.value = authRepository.currentSession()?.baseUrl.orEmpty()
            _isRefreshing.value = true
            _error.value = null
            libraryRepository.refreshTracks(collectionId).fold(
                onSuccess = { _error.value = null },
                onFailure = { throwable ->
                    if (throwable is CancellationException) throw throwable
                    SyncTrace.w("server request failed", throwable)
                    _error.value = ErrorMapper.map(throwable, isNetworkConnected())
                },
            )
            _isRefreshing.value = false
        }
    }

    fun showMore() {
        _visibleLimit.value += VISIBLE_TRACKS_PAGE_SIZE
    }

    companion object {
        const val VISIBLE_TRACKS_PAGE_SIZE = 30
    }
}
