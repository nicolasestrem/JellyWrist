package com.example.jellywrist.ui.screens.library

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.auth.AuthSession
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackEntity
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.jellyfin.JellyfinBackend
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.support.FakeCollectionDao
import com.example.jellywrist.support.FakeCollectionTrackDao
import com.example.jellywrist.support.FakeTokenStore
import com.example.jellywrist.support.FakeTrackDao
import com.example.jellywrist.sync.ConsentPrompt
import com.example.jellywrist.sync.KeepOnWatchCoordinator
import com.example.jellywrist.sync.SyncControl
import com.example.jellywrist.sync.SyncPreconditions
import com.example.jellywrist.ui.error.UiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.ServerDiscoveryInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionDetailViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var server: MockWebServer
    private lateinit var collectionDao: FakeCollectionDao
    private lateinit var trackDao: FakeTrackDao
    private lateinit var collectionTrackDao: FakeCollectionTrackDao
    private lateinit var syncControl: RecordingSyncControl
    private lateinit var preconditions: FakePreconditions
    private lateinit var authRepository: AuthRepository
    private lateinit var libraryRepository: LibraryRepository
    private var networkConnected = true

    private val userUuid = "11111111-2222-3333-4444-555555555555"
    private val collectionUuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        server = MockWebServer()
        server.start()

        collectionDao = FakeCollectionDao()
        trackDao = FakeTrackDao()
        collectionTrackDao = FakeCollectionTrackDao(collectionDao, trackDao)
        syncControl = RecordingSyncControl()
        preconditions = FakePreconditions()
        networkConnected = true

        val baseUrl = server.url("/").toString().trimEnd('/')
        val tokenStore = FakeTokenStore().apply {
            save(
                AuthSession(
                    baseUrl = baseUrl,
                    accessToken = "token",
                    userId = userUuid,
                    userName = "tester",
                    serverId = "server-1",
                ),
            )
        }
        val backend = OkHttpBackend()
        authRepository = AuthRepository(backend, tokenStore)
        libraryRepository = LibraryRepository(
            authRepository = authRepository,
            backend = backend,
            collectionDao = collectionDao,
            trackDao = trackDao,
            collectionTrackDao = collectionTrackDao,
            syncControl = syncControl,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun createViewModel(refreshOnInit: Boolean = false) = CollectionDetailViewModel(
        collectionId = collectionUuid,
        libraryRepository = libraryRepository,
        authRepository = authRepository,
        keepOnWatch = KeepOnWatchCoordinator(syncControl, preconditions),
        isNetworkConnected = { networkConnected },
        refreshOnInit = refreshOnInit,
    )

    @Test
    fun `visibleTracks caps at 30 and showMore reveals subsequent pages`() = runTest {
        collectionDao.upsertAll(
            listOf(CollectionEntity(id = collectionUuid, type = CollectionType.ALBUM, name = "Long Album")),
        )
        val tracks = (1..75).map { i ->
            TrackEntity(id = "t-$i", title = "Track $i", sizeBytes = 100L)
        }
        trackDao.upsertAll(tracks)
        collectionTrackDao.insertAll(
            tracks.mapIndexed { idx, t -> CollectionTrackEntity(collectionUuid, t.id, idx) },
        )

        val vm = createViewModel()

        vm.uiState.test {
            val page1 = awaitMatching { it.visibleTracks.size == CollectionDetailViewModel.VISIBLE_TRACKS_PAGE_SIZE }
            assertEquals(30, page1.visibleTracks.size)
            assertEquals(45, page1.remainingTrackCount)
            assertEquals(75, page1.totalTrackCount)
            assertFalse("an album has one artist", page1.showTrackArtists)
            assertEquals(29, page1.visibleTracks.last().fullIndex)

            vm.showMore()
            val page2 = awaitMatching { it.visibleTracks.size == 60 }
            assertEquals(60, page2.visibleTracks.size)
            assertEquals(15, page2.remainingTrackCount)

            vm.showMore()
            val page3 = awaitMatching { it.visibleTracks.size == 75 }
            assertEquals(75, page3.visibleTracks.size)
            assertEquals(0, page3.remainingTrackCount)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unsupportedCount and readyCount reflect track states`() = runTest {
        collectionDao.upsertAll(
            listOf(CollectionEntity(id = collectionUuid, type = CollectionType.PLAYLIST, name = "Mix")),
        )
        val tracks = listOf(
            TrackEntity(id = "t1", title = "R1", durationMs = 61_000L, state = TrackState.READY),
            TrackEntity(id = "t2", title = "R2", state = TrackState.READY),
            TrackEntity(id = "t3", title = "U1", state = TrackState.UNSUPPORTED),
            TrackEntity(id = "t4", title = "U2", state = TrackState.UNSUPPORTED),
            TrackEntity(id = "t5", title = "U3", state = TrackState.UNSUPPORTED),
            TrackEntity(id = "t6", title = "Q1", state = TrackState.TO_DOWNLOAD),
        )
        trackDao.upsertAll(tracks)
        collectionTrackDao.insertAll(
            tracks.mapIndexed { idx, t -> CollectionTrackEntity(collectionUuid, t.id, idx) },
        )

        val vm = createViewModel()

        vm.uiState.test {
            val state = awaitMatching { it.totalTrackCount == 6 }
            assertEquals(2, state.readyCount)
            assertEquals(3, state.unsupportedCount)
            assertEquals(61_000L, state.visibleTracks.first().durationMs)
            assertTrue("a playlist mixes artists", state.showTrackArtists)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an album whose tracks have no image shows its own cover`() = runTest {
        collectionDao.upsertAll(
            listOf(
                CollectionEntity(
                    id = collectionUuid,
                    type = CollectionType.ALBUM,
                    name = "Album",
                    imageTag = "album-tag",
                ),
            ),
        )
        trackDao.upsertAll(listOf(TrackEntity(id = "t1", title = "One")))
        collectionTrackDao.insertAll(listOf(CollectionTrackEntity(collectionUuid, "t1", 0)))

        createViewModel().uiState.test {
            val state = awaitMatching { it.totalTrackCount == 1 }
            // The tag belongs to the album: with the track's ID the server has no image to send.
            assertEquals(collectionUuid, state.heroTrackId)
            assertEquals("album-tag", state.heroImageTag)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `togglePinned gates Room pin and sync behind consent and schedules orphan purge on unpin`() = runTest {
        collectionDao.upsertAll(
            listOf(CollectionEntity(id = collectionUuid, type = CollectionType.PLAYLIST, name = "Roadtrip", pinned = false)),
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"Items":[],"TotalRecordCount":0,"StartIndex":0}""")
        }
        preconditions.unmetered = false
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.collectionName == "Roadtrip" && !it.pinned }

            // GAP-020: consent prompt must appear BEFORE Room is mutated.
            vm.togglePinned()
            val prompted = awaitMatching { it.consentPrompt == ConsentPrompt.Metered }
            assertFalse("Collection must stay unpinned until consent is confirmed", prompted.pinned)
            assertEquals(emptyList<Pair<Boolean, Boolean>>(), syncControl.syncNowCalls)

            // Dismissing consent leaves the collection unpinned and schedules nothing.
            vm.dismissConsent()
            val dismissed = awaitMatching { it.consentPrompt == null }
            assertFalse(dismissed.pinned)
            assertEquals(emptyList<Pair<Boolean, Boolean>>(), syncControl.syncNowCalls)

            // Confirming consent pins the collection and triggers syncNow.
            vm.togglePinned()
            awaitMatching { it.consentPrompt == ConsentPrompt.Metered }
            vm.confirmConsent()
            val pinned = awaitMatching { it.pinned && it.consentPrompt == null }
            assertTrue(pinned.pinned)
            syncControl.awaitSyncNowCount(1)
            assertEquals(listOf(true to false), syncControl.syncNowCalls)

            // Unpinning does not prompt, does not call syncNow, and schedules automatic orphan purge.
            vm.togglePinned()
            val unpinned = awaitMatching { !it.pinned }
            assertFalse(unpinned.pinned)
            assertNull(unpinned.consentPrompt)
            syncControl.awaitAutomaticOneShotCount(1)
            assertEquals(1, syncControl.syncNowCalls.size)
            assertEquals(1, syncControl.automaticOneShotCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refresh failure exposes classified UiError`() = runTest {
        collectionDao.upsertAll(
            listOf(CollectionEntity(id = collectionUuid, type = CollectionType.ALBUM, name = "Album")),
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                MockResponse().setResponseCode(500).setBody("internal diagnostic message")
        }

        val vm = createViewModel(refreshOnInit = true)

        vm.uiState.test {
            val failed = awaitMatching { it.error != null && !it.isRefreshing }
            assertEquals(UiError.ServerError, failed.error)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun <T> ReceiveTurbine<T>.awaitMatching(predicate: (T) -> Boolean): T {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    private class RecordingSyncControl : SyncControl {
        private val _syncNowCalls = MutableStateFlow<List<Pair<Boolean, Boolean>>>(emptyList())
        private val _automaticOneShotCalls = MutableStateFlow(0)

        val syncNowCalls: List<Pair<Boolean, Boolean>> get() = _syncNowCalls.value
        val automaticOneShotCalls: Int get() = _automaticOneShotCalls.value

        override suspend fun syncNow(allowMetered: Boolean, allowLowBattery: Boolean) {
            _syncNowCalls.update { it + (allowMetered to allowLowBattery) }
        }

        override suspend fun scheduleAutomaticOneShot() {
            _automaticOneShotCalls.update { it + 1 }
        }

        suspend fun awaitSyncNowCount(count: Int) {
            val reached = withContext(Dispatchers.Default) {
                withTimeoutOrNull(5_000) {
                    _syncNowCalls.first { it.size >= count }
                }
            }
            if (reached == null) {
                throw AssertionError(
                    "Timed out waiting for syncNowCalls size >= $count (actual: ${_syncNowCalls.value.size})",
                )
            }
        }

        suspend fun awaitAutomaticOneShotCount(count: Int) {
            val reached = withContext(Dispatchers.Default) {
                withTimeoutOrNull(5_000) {
                    _automaticOneShotCalls.first { it >= count }
                }
            }
            if (reached == null) {
                throw AssertionError(
                    "Timed out waiting for automaticOneShotCalls >= $count (actual: ${_automaticOneShotCalls.value})",
                )
            }
        }
    }

    private class FakePreconditions : SyncPreconditions {
        var unmetered = true
        var warnBeforeManualSync = false

        override fun isUnmetered(): Boolean = unmetered

        override fun shouldWarnBeforeManualSync(): Boolean = warnBeforeManualSync
    }

    private inner class OkHttpBackend : JellyfinBackend {
        private val factory = OkHttpFactory()

        override fun discoverServers(): Flow<ServerDiscoveryInfo> = emptyFlow()

        override fun apiClient(baseUrl: String, accessToken: String?): ApiClient = factory.create(
            baseUrl = server.url("/").toString().trimEnd('/'),
            accessToken = accessToken,
            clientInfo = ClientInfo("JellyWrist-test", "0.1.0"),
            deviceInfo = DeviceInfo("test-device", "test"),
            httpClientOptions = HttpClientOptions(),
            socketConnectionFactory = factory,
        )
    }
}
