package com.example.jellywrist.ui.screens.browse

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
import com.example.jellywrist.support.FakeSyncControl
import com.example.jellywrist.support.FakeTokenStore
import com.example.jellywrist.support.FakeTrackDao
import com.example.jellywrist.ui.error.UiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var server: MockWebServer
    private lateinit var collectionDao: FakeCollectionDao
    private lateinit var trackDao: FakeTrackDao
    private lateinit var collectionTrackDao: FakeCollectionTrackDao
    private lateinit var libraryRepository: LibraryRepository
    private lateinit var authRepository: AuthRepository
    private var networkConnected = true

    private val userUuid = "11111111-2222-3333-4444-555555555555"

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        server = MockWebServer()
        server.start()

        collectionDao = FakeCollectionDao()
        trackDao = FakeTrackDao()
        collectionTrackDao = FakeCollectionTrackDao(collectionDao, trackDao)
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
            syncControl = FakeSyncControl(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun createViewModel(refreshOnInit: Boolean = true) = BrowseViewModel(
        libraryRepository = libraryRepository,
        collectionTrackDao = collectionTrackDao,
        authRepository = authRepository,
        isNetworkConnected = { networkConnected },
        refreshOnInit = refreshOnInit,
    )

    @Test
    fun `lazy refresh fetches only active category on init and category switch`() = runTest {
        val requests = mutableListOf<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val itemTypes = request.requestUrl?.queryParameter("includeItemTypes")
                requests.add(itemTypes ?: path)
                val body = when (itemTypes) {
                    "Playlist" -> """{"Items":[{"Id":"aaaaaaaa-0000-0000-0000-000000000001","Type":"Playlist","Name":"P1","ChildCount":3}],"TotalRecordCount":1,"StartIndex":0}"""
                    "MusicAlbum" -> """{"Items":[{"Id":"bbbbbbbb-0000-0000-0000-000000000001","Type":"MusicAlbum","Name":"A1","ChildCount":8}],"TotalRecordCount":1,"StartIndex":0}"""
                    else -> """{"Items":[{"Id":"cccccccc-0000-0000-0000-000000000001","Type":"MusicArtist","Name":"Art1"}],"TotalRecordCount":1,"StartIndex":0}"""
                }
                return jsonResponse(body)
            }
        }

        val vm = createViewModel(refreshOnInit = true)

        vm.uiState.test {
            val playlistsState = awaitMatching {
                it.selectedCategory == BrowseCategory.PLAYLISTS && it.items.size == 1 && !it.isLoading
            }
            assertEquals("P1", playlistsState.items.single().name)
            assertEquals(1, requests.size)
            assertEquals("Playlist", requests.single())

            // Switching to ALBUMS fetches only MusicAlbum.
            vm.selectCategory(BrowseCategory.ALBUMS)
            val albumsState = awaitMatching {
                it.selectedCategory == BrowseCategory.ALBUMS &&
                    it.items.singleOrNull()?.name == "A1" &&
                    !it.isLoading
            }
            assertEquals("A1", albumsState.items.single().name)
            assertEquals(listOf("Playlist", "MusicAlbum"), requests)

            // Switching back to PLAYLISTS uses cached data without another network call.
            vm.selectCategory(BrowseCategory.PLAYLISTS)
            val cachedPlaylists = awaitMatching {
                it.selectedCategory == BrowseCategory.PLAYLISTS &&
                    it.items.singleOrNull()?.name == "P1"
            }
            assertEquals("P1", cachedPlaylists.items.single().name)
            assertEquals(2, requests.size)

            // Switching to ARTISTS fetches AlbumArtists once.
            vm.selectCategory(BrowseCategory.ARTISTS)
            val artistsState = awaitMatching {
                it.selectedCategory == BrowseCategory.ARTISTS &&
                    it.items.singleOrNull()?.name == "Art1" &&
                    !it.isLoading
            }
            assertEquals("Art1", artistsState.items.single().name)
            assertEquals(3, requests.size)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `collections kept on the watch come first, with their progress`() = runTest {
        collectionDao.upsertAll(
            listOf(
                CollectionEntity(id = "a", type = CollectionType.PLAYLIST, name = "Alpha"),
                CollectionEntity(
                    id = LibraryRepository.RANDOM_COLLECTION_ID,
                    type = CollectionType.PLAYLIST,
                    name = "A mix",
                    pinned = true,
                    localOnly = true,
                ),
                CollectionEntity(id = "z", type = CollectionType.PLAYLIST, name = "Zulu", pinned = true),
                CollectionEntity(id = "k", type = CollectionType.PLAYLIST, name = "Kilo", pinned = true),
            ),
        )
        trackDao.upsertAll(
            listOf(
                TrackEntity(id = "t1", title = "One", state = TrackState.READY),
                TrackEntity(id = "t2", title = "Two", state = TrackState.ERROR),
                TrackEntity(id = "t3", title = "Three", state = TrackState.PENDING_BUDGET),
            ),
        )
        collectionTrackDao.insertAll(
            listOf(
                CollectionTrackEntity("k", "t1", 0),
                CollectionTrackEntity("k", "t2", 1),
                CollectionTrackEntity("z", "t3", 0),
            ),
        )
        val vm = createViewModel(refreshOnInit = false)

        vm.uiState.test {
            val items = awaitMatching { it.items.size == 4 }.items
            assertEquals(listOf("k", "z", LibraryRepository.RANDOM_COLLECTION_ID, "a"), items.map { it.id })
            assertEquals(CollectionSyncStatus.Errors(1), items[0].status)
            assertEquals(CollectionSyncStatus.WaitingForSpace, items[1].status)
            assertNull(items[3].status)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `display window caps at 40 items and showMore reveals next pages`() = runTest {
        val entities = (1..85).map { i ->
            CollectionEntity(
                id = "pl-%03d".format(i),
                type = CollectionType.PLAYLIST,
                name = "Playlist %03d".format(i),
            )
        }
        collectionDao.upsertAll(entities)

        val vm = createViewModel(refreshOnInit = false)

        vm.uiState.test {
            val page1 = awaitMatching { it.items.size == BrowseViewModel.VISIBLE_PAGE_SIZE }
            assertEquals(40, page1.items.size)
            assertEquals(45, page1.remainingCount)

            vm.showMore()
            val page2 = awaitMatching { it.items.size == 80 }
            assertEquals(80, page2.items.size)
            assertEquals(5, page2.remainingCount)

            vm.showMore()
            val page3 = awaitMatching { it.items.size == 85 }
            assertEquals(85, page3.items.size)
            assertEquals(0, page3.remainingCount)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refresh failure maps to classified UiError and retry clears it`() = runTest {
        var statusCode = 500
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (statusCode == 200) {
                    jsonResponse("""{"Items":[],"TotalRecordCount":0,"StartIndex":0}""")
                } else {
                    MockResponse().setResponseCode(statusCode)
                }
        }

        val vm = createViewModel(refreshOnInit = true)

        vm.uiState.test {
            val err500 = awaitMatching { it.error != null && !it.isLoading }
            assertEquals(UiError.ServerError, err500.error)

            statusCode = 401
            vm.refresh()
            val err401 = awaitMatching { it.error == UiError.AuthExpired && !it.isLoading }
            assertEquals(UiError.AuthExpired, err401.error)

            statusCode = 200
            vm.refresh()
            val recovered = awaitMatching { it.error == null && !it.isLoading }
            assertNull(recovered.error)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun jsonResponse(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private suspend fun <T> ReceiveTurbine<T>.awaitMatching(predicate: (T) -> Boolean): T {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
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
