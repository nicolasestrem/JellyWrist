package com.example.jellywrist.ui.screens.hub

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackEntity
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.support.FakeCollectionDao
import com.example.jellywrist.support.FakeCollectionTrackDao
import com.example.jellywrist.support.FakeTrackDao
import com.example.jellywrist.sync.SyncBlockers
import com.example.jellywrist.sync.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HubViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var collectionDao: FakeCollectionDao
    private lateinit var trackDao: FakeTrackDao
    private lateinit var collectionTrackDao: FakeCollectionTrackDao
    private lateinit var settingsFlow: MutableStateFlow<SyncSettings>
    private lateinit var syncStateFlow: MutableStateFlow<SyncState>
    private lateinit var syncBlockerFlow: MutableStateFlow<String?>
    private lateinit var isUnmeteredFlow: MutableStateFlow<Boolean>
    private lateinit var isChargingFlow: MutableStateFlow<Boolean>
    private lateinit var transferringFlow: MutableStateFlow<Boolean>

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        collectionDao = FakeCollectionDao()
        trackDao = FakeTrackDao()
        collectionTrackDao = FakeCollectionTrackDao(collectionDao, trackDao)
        settingsFlow = MutableStateFlow(
            // Both conditions on, so the "waiting for" states can be reached.
            SyncSettings.DEFAULT.copy(requiresCharging = true, unmeteredOnly = true),
        )
        syncStateFlow = MutableStateFlow(SyncState.IDLE)
        syncBlockerFlow = MutableStateFlow(null)
        isUnmeteredFlow = MutableStateFlow(true)
        isChargingFlow = MutableStateFlow(true)
        transferringFlow = MutableStateFlow(false)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = HubViewModel(
        pinnedCollectionsFlow = collectionDao.observePinned(),
        stateCountsFlow = collectionTrackDao.observeStateCounts(),
        settingsFlow = settingsFlow,
        storedBytesFlow = trackDao.observeStoredBytes(),
        syncStateFlow = syncStateFlow,
        syncBlockerFlow = syncBlockerFlow,
        isUnmeteredFlow = isUnmeteredFlow,
        isChargingFlow = isChargingFlow,
        transferringFlow = transferringFlow,
        baseUrlProvider = { "https://jellyfin.example.com" },
    )

    @Test
    fun `empty state when no collections are pinned`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            assertFalse("nothing is known before the database answers", HubUiState().isLoaded)
            val state = awaitMatching { it.isLoaded }
            assertEquals("https://jellyfin.example.com", state.baseUrl)
            assertTrue(state.pinnedCollections.isEmpty())
            assertNull(state.randomMixActiveCount)
            assertEquals(HubSyncStatus.SYNCED, state.syncStatus)
            assertEquals(0L, state.usedBytes)
            assertEquals(SyncSettings.DEFAULT_QUOTA_BYTES, state.quotaBytes)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `pinned collections sort non-local playlists before random mix`() = runTest {
        collectionDao.upsertAll(
            listOf(
                CollectionEntity(
                    id = LibraryRepository.RANDOM_COLLECTION_ID,
                    type = CollectionType.PLAYLIST,
                    name = "A-Random Mix",
                    pinned = true,
                    localOnly = true,
                    trackCount = 50,
                ),
                CollectionEntity(
                    id = "p-zebra",
                    type = CollectionType.PLAYLIST,
                    name = "Zebra",
                    pinned = true,
                    localOnly = false,
                ),
                CollectionEntity(
                    id = "p-alpha",
                    type = CollectionType.PLAYLIST,
                    name = "Alpha",
                    pinned = true,
                    localOnly = false,
                ),
                CollectionEntity(
                    id = "p-unpinned",
                    type = CollectionType.PLAYLIST,
                    name = "Unpinned",
                    pinned = false,
                    localOnly = false,
                ),
            ),
        )
        val vm = createViewModel()

        vm.uiState.test {
            val state = awaitMatching { it.pinnedCollections.size == 3 }
            assertEquals(
                listOf("p-alpha", "p-zebra", LibraryRepository.RANDOM_COLLECTION_ID),
                state.pinnedCollections.map { it.id },
            )
            assertEquals(listOf(false, false, true), state.pinnedCollections.map { it.isLocalRandomMix })
            assertEquals(50, state.randomMixActiveCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `state counts from observeStateCounts drive collection and hub sync statuses`() = runTest {
        collectionDao.upsertAll(
            listOf(
                CollectionEntity(
                    id = "p1",
                    type = CollectionType.PLAYLIST,
                    name = "Commute",
                    pinned = true,
                    localOnly = false,
                    trackCount = 2,
                ),
            ),
        )
        trackDao.upsertAll(
            listOf(
                TrackEntity(id = "t1", title = "One", sizeBytes = 100L, state = TrackState.READY),
                TrackEntity(id = "t2", title = "Two", sizeBytes = 200L, state = TrackState.TO_DOWNLOAD),
            ),
        )
        collectionTrackDao.insertAll(
            listOf(
                CollectionTrackEntity("p1", "t1", 0),
                CollectionTrackEntity("p1", "t2", 1),
            ),
        )
        val vm = createViewModel()

        vm.uiState.test {
            val queued = awaitMatching { it.pinnedCollections.singleOrNull()?.status is CollectionSyncStatus.Queued }
            assertEquals(CollectionSyncStatus.Queued(done = 1, total = 2), queued.pinnedCollections.single().status)
            assertEquals(100L, queued.usedBytes)
            assertEquals(HubSyncStatus.QUEUED, queued.syncStatus)

            // Waiting for Wi-Fi when unmeteredOnly=true and network becomes metered.
            isUnmeteredFlow.value = false
            val wifiWait = awaitMatching { it.syncStatus == HubSyncStatus.WAITING_WIFI }
            assertEquals(CollectionSyncStatus.WaitingForWifi, wifiWait.pinnedCollections.single().status)

            // Waiting for charger when unmetered but off charger.
            isUnmeteredFlow.value = true
            isChargingFlow.value = false
            val chargerWait = awaitMatching { it.syncStatus == HubSyncStatus.WAITING_CHARGER }
            assertEquals(CollectionSyncStatus.WaitingForCharger, chargerWait.pinnedCollections.single().status)

            // Downloading state.
            isChargingFlow.value = true
            trackDao.updateState("t2", TrackState.DOWNLOADING)
            val downloading = awaitMatching {
                it.pinnedCollections.singleOrNull()?.status is CollectionSyncStatus.Downloading &&
                    it.syncStatus == HubSyncStatus.QUEUED
            }
            assertEquals(
                CollectionSyncStatus.Downloading(done = 1, total = 2),
                downloading.pinnedCollections.single().status,
            )
            // Queued so far: Room keeps DOWNLOADING on a paused track, so only the live state
            // means "syncing".
            transferringFlow.value = true
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCING }
            transferringFlow.value = false
            isUnmeteredFlow.value = false
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_WIFI }
            isUnmeteredFlow.value = true

            // Pending budget -> WaitingForSpace.
            trackDao.updateState("t2", TrackState.PENDING_BUDGET)
            val spaceWait = awaitMatching { it.syncStatus == HubSyncStatus.WAITING_SPACE }
            assertEquals(CollectionSyncStatus.WaitingForSpace, spaceWait.pinnedCollections.single().status)

            // Errors -> Errors(1).
            trackDao.updateState("t2", TrackState.ERROR)
            val errors = awaitMatching { it.pinnedCollections.singleOrNull()?.status is CollectionSyncStatus.Errors }
            assertEquals(CollectionSyncStatus.Errors(1), errors.pinnedCollections.single().status)

            // All done (READY + UNSUPPORTED) -> Ready(2, 2) and SYNCED.
            trackDao.updateState("t2", TrackState.UNSUPPORTED)
            val ready = awaitMatching {
                it.pinnedCollections.singleOrNull()?.status is CollectionSyncStatus.Ready &&
                    it.usedBytes == 300L
            }
            assertEquals(CollectionSyncStatus.Ready(ready = 2, total = 2), ready.pinnedCollections.single().status)
            assertEquals(300L, ready.usedBytes)
            assertEquals(HubSyncStatus.SYNCED, ready.syncStatus)

            // Blocker surfaces even when queued.
            syncStateFlow.value = SyncState.QUEUED
            syncBlockerFlow.value = SyncBlockers.METERED_CONFIRMATION_REQUIRED
            val blocked = awaitMatching { it.syncStatus == HubSyncStatus.WAITING_WIFI }
            assertEquals(HubSyncStatus.WAITING_WIFI, blocked.syncStatus)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun <T> ReceiveTurbine<T>.awaitMatching(predicate: (T) -> Boolean): T {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }
}
