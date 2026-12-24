package com.example.jellywrist.ui.screens.browse

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackDao
import com.example.jellywrist.data.db.CollectionTrackStateCounts
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.ui.error.ErrorMapper
import com.example.jellywrist.ui.error.UiError
import com.example.jellywrist.util.SyncTrace
import com.google.android.horologist.networks.status.NetworkRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BrowseCategory {
    PLAYLISTS,
    ALBUMS,
    ARTISTS,
}

@Immutable
data class CollectionItemUi(
    val id: String,
    val name: String,
    val isLocalRandomMix: Boolean,
    val imageTag: String?,
    val estimatedBytes: Long,
    val trackCount: Int,
    val pinned: Boolean,
    val status: CollectionSyncStatus? = null,
)

@Immutable
data class BrowseUiState(
    val selectedCategory: BrowseCategory = BrowseCategory.PLAYLISTS,
    val items: List<CollectionItemUi> = emptyList(),
    val remainingCount: Int = 0,
    val isLoading: Boolean = false,
    val error: UiError? = null,
    val baseUrl: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BrowseViewModel internal constructor(
    private val libraryRepository: LibraryRepository,
    private val collectionTrackDao: CollectionTrackDao,
    private val authRepository: AuthRepository,
    private val isNetworkConnected: () -> Boolean,
    refreshOnInit: Boolean = true,
) : ViewModel() {

    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        collectionTrackDao: CollectionTrackDao,
        authRepository: AuthRepository,
        networkRepository: NetworkRepository,
    ) : this(
        libraryRepository = libraryRepository,
        collectionTrackDao = collectionTrackDao,
        authRepository = authRepository,
        isNetworkConnected = { networkRepository.networkStatus.value.activeNetwork != null },
        refreshOnInit = true,
    )

    private val _selectedCategory = MutableStateFlow(BrowseCategory.PLAYLISTS)
    private val _visibleLimit = MutableStateFlow(VISIBLE_PAGE_SIZE)
    private val _isLoading = MutableStateFlow(false)
    private val _error = MutableStateFlow<UiError?>(null)
    private val _baseUrl = MutableStateFlow(authRepository.currentSession()?.baseUrl.orEmpty())
    private val refreshedCategories = mutableSetOf<BrowseCategory>()

    private val collectionsForCategory = _selectedCategory.flatMapLatest { category ->
        libraryRepository.observeCollections(category.toCollectionType())
    }

    val uiState: StateFlow<BrowseUiState> = combine(
        _selectedCategory,
        collectionsForCategory,
        collectionTrackDao.observeStateCounts(),
        _visibleLimit,
        combine(_isLoading, _error, _baseUrl) { loading, error, baseUrl ->
            Triple(loading, error, baseUrl)
        },
    ) { category, collections, stateCounts, limit, (loading, error, baseUrl) ->
        val countsByCollection = stateCounts.associateBy { it.collectionId }
        val sorted = collections.sortedWith(
            // What is on the watch comes first: it plays without a connection.
            compareByDescending<CollectionEntity> { it.pinned }
                .thenBy { it.localOnly }
                .thenBy { (it.sortName ?: it.name).lowercase() },
        )
        val visible = sorted.take(limit).map { entity ->
            val counts = countsByCollection[entity.id]
            CollectionItemUi(
                id = entity.id,
                name = entity.name,
                isLocalRandomMix = entity.localOnly,
                imageTag = entity.imageTag,
                estimatedBytes = entity.estimatedBytes,
                trackCount = counts?.total?.takeIf { it > 0 } ?: entity.trackCount,
                pinned = entity.pinned,
                status = if (entity.pinned) resolvePinnedStatus(counts, entity.trackCount) else null,
            )
        }
        BrowseUiState(
            selectedCategory = category,
            items = visible,
            remainingCount = (sorted.size - visible.size).coerceAtLeast(0),
            isLoading = loading,
            error = error,
            baseUrl = baseUrl,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowseUiState())

    init {
        if (refreshOnInit) {
            refreshCategory(BrowseCategory.PLAYLISTS)
        }
    }

    fun selectCategory(category: BrowseCategory) {
        if (_selectedCategory.value != category) {
            _selectedCategory.value = category
            _visibleLimit.value = VISIBLE_PAGE_SIZE
            _error.value = null
            if (category !in refreshedCategories) {
                refreshCategory(category)
            }
        }
    }

    fun refresh() {
        refreshCategory(_selectedCategory.value)
    }

    fun showMore() {
        _visibleLimit.value += VISIBLE_PAGE_SIZE
    }

    private fun refreshCategory(category: BrowseCategory) {
        viewModelScope.launch {
            _baseUrl.value = authRepository.currentSession()?.baseUrl.orEmpty()
            _isLoading.value = true
            _error.value = null
            val result = libraryRepository.refreshCollections(category.toCollectionType())
            result.fold(
                onSuccess = {
                    refreshedCategories.add(category)
                    if (_selectedCategory.value == category) {
                        _error.value = null
                    }
                },
                onFailure = { throwable ->
                    if (throwable is CancellationException) throw throwable
                    SyncTrace.w("server request failed", throwable)
                    if (_selectedCategory.value == category) {
                        _error.value = ErrorMapper.map(throwable, isNetworkConnected())
                    }
                },
            )
            _isLoading.value = false
        }
    }

    private fun BrowseCategory.toCollectionType(): CollectionType = when (this) {
        BrowseCategory.PLAYLISTS -> CollectionType.PLAYLIST
        BrowseCategory.ALBUMS -> CollectionType.ALBUM
        BrowseCategory.ARTISTS -> CollectionType.ARTIST
    }

    private fun resolvePinnedStatus(
        counts: CollectionTrackStateCounts?,
        fallbackCount: Int,
    ): CollectionSyncStatus {
        if (counts == null || counts.total == 0) {
            return CollectionSyncStatus.Queued(done = 0, total = fallbackCount)
        }
        val done = counts.ready + counts.unsupported
        return when {
            counts.downloading > 0 -> CollectionSyncStatus.Downloading(done = done, total = counts.total)
            counts.error > 0 && counts.toDownload == 0 -> CollectionSyncStatus.Errors(counts.error)
            counts.pendingBudget > 0 && counts.toDownload == 0 -> CollectionSyncStatus.WaitingForSpace
            counts.toDownload > 0 -> CollectionSyncStatus.Queued(done = done, total = counts.total)
            else -> CollectionSyncStatus.Ready(ready = done, total = counts.total)
        }
    }

    companion object {
        const val VISIBLE_PAGE_SIZE = 40
    }
}
