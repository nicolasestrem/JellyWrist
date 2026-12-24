package com.example.jellywrist.ui.screens.random

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.auth.AuthSession
import com.example.jellywrist.data.jellyfin.JellyfinBackend
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.support.FakeCollectionDao
import com.example.jellywrist.support.FakeCollectionTrackDao
import com.example.jellywrist.support.FakeSettingsRepository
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
class RandomMixViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var server: MockWebServer
    private lateinit var collectionDao: FakeCollectionDao
    private lateinit var trackDao: FakeTrackDao
    private lateinit var collectionTrackDao: FakeCollectionTrackDao
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var syncControl: RecordingSyncControl
    private lateinit var preconditions: FakePreconditions
    private lateinit var authRepository: AuthRepository
    private lateinit var libraryRepository: LibraryRepository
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
        settingsRepository = FakeSettingsRepository()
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

    private fun createViewModel() = RandomMixViewModel(
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        authRepository = authRepository,
        keepOnWatch = KeepOnWatchCoordinator(syncControl, preconditions),
        isNetworkConnected = { networkConnected },
    )

    @Test
    fun `selectCount supports presets and clamps above 200`() = runTest {
        assertEquals(listOf(50, 100, 150, 200), LibraryRepository.RANDOM_PRESETS)
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.selectCount(150)
            val at150 = awaitMatching { it.selectedCount == 150 }
            assertEquals(150, at150.selectedCount)

            vm.selectCount(500)
            val clamped = awaitMatching { it.selectedCount == 200 }
            assertEquals(200, clamped.selectedCount)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `syncMix gates Room mutation behind consent and leaves Room untouched on dismiss`() = runTest {
        preconditions.warnBeforeManualSync = true
        preconditions.unmetered = false
        server.dispatcher = tracksDispatcher(count = 5)
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.syncMix()
            val batteryPrompt = awaitMatching { it.consentPrompt == ConsentPrompt.Battery }
            assertFalse(batteryPrompt.hasActiveMix)
            assertEquals(0, server.requestCount)
            assertNull(collectionDao.rows[LibraryRepository.RANDOM_COLLECTION_ID])

            // Dismiss leaves Room and server untouched.
            vm.dismissConsent()
            val dismissed = awaitMatching { it.consentPrompt == null }
            assertFalse(dismissed.hasActiveMix)
            assertEquals(0, server.requestCount)
            assertNull(collectionDao.rows[LibraryRepository.RANDOM_COLLECTION_ID])

            // Confirm Battery -> moves to Metered without mutating yet.
            vm.syncMix()
            awaitMatching { it.consentPrompt == ConsentPrompt.Battery }
            vm.confirmConsent()
            awaitMatching { it.consentPrompt == ConsentPrompt.Metered }
            assertEquals(0, server.requestCount)
            assertNull(collectionDao.rows[LibraryRepository.RANDOM_COLLECTION_ID])

            // Confirm Metered -> syncRandomSongs executes and syncNow runs.
            vm.confirmConsent()
            val synced = awaitMatching { it.hasActiveMix && !it.isSyncingMix }
            assertEquals(5, synced.activeTrackCount)
            assertEquals(1, server.requestCount)
            syncControl.awaitSyncNowCount(1)
            assertEquals(listOf(true to true), syncControl.syncNowCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `zero tracks from server sets emptyServerResult without pinning or scheduling a sync`() = runTest {
        server.dispatcher = tracksDispatcher(count = 0)
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.syncMix()
            val result = awaitMatching { it.emptyServerResult && !it.isSyncingMix }
            assertTrue(result.emptyServerResult)
            assertFalse(result.hasActiveMix)
            assertNull(result.error)
            assertNull(collectionDao.rows[LibraryRepository.RANDOM_COLLECTION_ID])
            assertEquals("an empty draw schedules nothing", emptyList<Pair<Boolean, Boolean>>(), syncControl.syncNowCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a failed draw does not schedule sync and a retry after it does`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(503)
        }
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.syncMix()
            val failed = awaitMatching { it.error != null && !it.isSyncingMix }
            assertEquals(UiError.ServerError, failed.error)
            assertEquals("a failed draw must not schedule a sync", emptyList<Pair<Boolean, Boolean>>(), syncControl.syncNowCalls)

            // Retry once the server answers again: the draw succeeds and the sync goes out.
            server.dispatcher = tracksDispatcher(count = 3)
            vm.syncMix()
            val retried = awaitMatching { it.error == null && it.hasActiveMix && !it.isSyncingMix }
            assertEquals(3, retried.activeTrackCount)
            syncControl.awaitSyncNowCount(1)
            assertEquals(listOf(false to false), syncControl.syncNowCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `preview tracks are capped at 10 and removeMix clears active mix`() = runTest {
        server.dispatcher = tracksDispatcher(count = 25)
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.syncMix()
            val synced = awaitMatching { it.hasActiveMix && it.totalTrackCount == 25 && !it.isSyncingMix }
            assertEquals(RandomMixViewModel.MAX_PREVIEW_TRACKS, synced.previewTracks.size)
            assertEquals(25, synced.activeTrackCount)

            vm.removeMix()
            val removed = awaitMatching { !it.hasActiveMix && it.totalTrackCount == 0 }
            assertEquals(0, removed.activeTrackCount)
            assertTrue(removed.previewTracks.isEmpty())
            assertEquals(1, syncControl.automaticOneShotCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `server error maps to classified UiError`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(503)
        }
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.selectedCount == 100 }

            vm.syncMix()
            val failed = awaitMatching { it.error != null && !it.isSyncingMix }
            assertEquals(UiError.ServerError, failed.error)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun tracksDispatcher(count: Int) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val items = (1..count).joinToString(",") { i ->
                val id = "%08x-0000-0000-0000-000000000000".format(i)
                """{"Id":"$id","Type":"Audio","Name":"Track $i","RunTimeTicks":10000000,"MediaSources":[{"Protocol":"File","Type":"Default","Container":"flac","Size":100,"IsRemote":false,"ReadAtNativeFramerate":false,"IgnoreDts":false,"IgnoreIndex":false,"GenPtsInput":false,"SupportsTranscoding":false,"SupportsDirectStream":true,"SupportsDirectPlay":true,"IsInfiniteStream":false,"RequiresOpening":false,"RequiresClosing":false,"RequiresLooping":false,"SupportsProbing":false,"TranscodingSubProtocol":"http","HasSegments":false,"MediaStreams":[{"Type":"Audio","Codec":"flac","Index":0,"IsInterlaced":false,"IsDefault":true,"IsForced":false,"IsHearingImpaired":false,"IsExternal":false,"IsTextSubtitleStream":false,"SupportsExternalStream":false}]}]}"""
            }
            return MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"Items":[$items],"TotalRecordCount":$count,"StartIndex":0}""")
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
        val syncNowCalls: List<Pair<Boolean, Boolean>> get() = _syncNowCalls.value
        var automaticOneShotCalls = 0

        override suspend fun syncNow(allowMetered: Boolean, allowLowBattery: Boolean) {
            _syncNowCalls.update { it + (allowMetered to allowLowBattery) }
        }

        /** The mix is shown as done just before the sync is requested, on another thread. */
        suspend fun awaitSyncNowCount(count: Int) {
            val reached = withContext(Dispatchers.Default) {
                withTimeoutOrNull(5_000) { _syncNowCalls.first { it.size >= count } }
            }
            if (reached == null) {
                throw AssertionError("Timed out waiting for $count syncNow calls (actual: $syncNowCalls)")
            }
        }

        override suspend fun scheduleAutomaticOneShot() {
            automaticOneShotCalls++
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
