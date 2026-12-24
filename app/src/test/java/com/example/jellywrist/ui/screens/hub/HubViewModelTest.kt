package com.example.jellywrist.ui.screens.hub

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackEntity
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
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
        syncStateFlow = syncStateFlow,
        syncBlockerFlow = syncBlockerFlow,
        isUnmeteredFlow = isUnmeteredFlow,
        isChargingFlow = isChargingFlow,
        transferringFlow = transferringFlow,
    )

    @Test
    fun `empty state when no collections are pinned`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            assertFalse("nothing is known before the database answers", HubUiState().isLoaded)
            val state = awaitMatching { it.isLoaded }
            assertFalse(state.hasMusicOnWatch)
            assertEquals(HubSyncStatus.SYNCED, state.syncStatus)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `state counts from observeStateCounts drive the sync status`() = runTest {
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
            val queued = awaitMatching { it.syncStatus == HubSyncStatus.QUEUED }
            assertTrue(queued.hasMusicOnWatch)

            // Waiting for Wi-Fi when unmeteredOnly=true and network becomes metered.
            isUnmeteredFlow.value = false
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_WIFI }

            // Waiting for charger when unmetered but off charger.
            isUnmeteredFlow.value = true
            isChargingFlow.value = false
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_CHARGER }

            // Room keeps DOWNLOADING on a paused track, so only the live state means "syncing".
            isChargingFlow.value = true
            trackDao.updateState("t2", TrackState.DOWNLOADING)
            awaitMatching { it.syncStatus == HubSyncStatus.QUEUED }
            transferringFlow.value = true
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCING }
            transferringFlow.value = false
            isUnmeteredFlow.value = false
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_WIFI }
            isUnmeteredFlow.value = true

            trackDao.updateState("t2", TrackState.PENDING_BUDGET)
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_SPACE }

            // All done: READY + UNSUPPORTED leaves nothing to download.
            trackDao.updateState("t2", TrackState.UNSUPPORTED)
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCED }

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
