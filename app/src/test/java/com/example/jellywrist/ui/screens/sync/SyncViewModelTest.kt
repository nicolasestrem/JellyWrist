package com.example.jellywrist.ui.screens.sync

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.data.storage.DeviceStorage
import com.example.jellywrist.download.DownloadProgress
import com.example.jellywrist.support.FakeTrackDao
import com.example.jellywrist.sync.ConsentPrompt
import com.example.jellywrist.sync.KeepOnWatchCoordinator
import com.example.jellywrist.sync.SyncControl
import com.example.jellywrist.sync.SyncPreconditions
import com.example.jellywrist.sync.SyncState
import com.example.jellywrist.ui.screens.hub.HubSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var trackDao: FakeTrackDao
    private lateinit var progressFlow: MutableStateFlow<List<DownloadProgress>>
    private lateinit var deviceStorage: CountingDeviceStorage
    private lateinit var settingsFlow: MutableStateFlow<SyncSettings>
    private lateinit var syncStateFlow: MutableStateFlow<SyncState>
    private lateinit var syncBlockerFlow: MutableStateFlow<String?>
    private lateinit var isUnmeteredFlow: MutableStateFlow<Boolean>
    private lateinit var isChargingFlow: MutableStateFlow<Boolean>
    private lateinit var syncControl: RecordingSyncControl
    private lateinit var preconditions: FakePreconditions

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        trackDao = FakeTrackDao()
        progressFlow = MutableStateFlow(emptyList())
        deviceStorage = CountingDeviceStorage()
        settingsFlow = MutableStateFlow(
            // Both conditions on, so the "waiting for" states can be reached.
            SyncSettings.DEFAULT.copy(requiresCharging = true, unmeteredOnly = true),
        )
        syncStateFlow = MutableStateFlow(SyncState.IDLE)
        syncBlockerFlow = MutableStateFlow(null)
        isUnmeteredFlow = MutableStateFlow(true)
        isChargingFlow = MutableStateFlow(true)
        syncControl = RecordingSyncControl()
        preconditions = FakePreconditions()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = SyncViewModel(
        trackDao = trackDao,
        progressFlow = progressFlow,
        deviceStorage = deviceStorage,
        settingsFlow = settingsFlow,
        syncStateFlow = syncStateFlow,
        syncBlockerFlow = syncBlockerFlow,
        isUnmeteredFlow = isUnmeteredFlow,
        isChargingFlow = isChargingFlow,
        keepOnWatch = KeepOnWatchCoordinator(syncControl, preconditions),
    )

    @Test
    fun `queue previews are bounded and READY tracks are omitted`() = runTest {
        val active = (1..20).map { i ->
            TrackEntity(
                id = "a-$i",
                title = "Active $i",
                sizeBytes = 100L,
                state = if (i <= 2) TrackState.DOWNLOADING else TrackState.TO_DOWNLOAD,
            )
        }
        val waiting = (1..8).map { i ->
            TrackEntity(id = "w-$i", title = "Waiting $i", sizeBytes = 100L, state = TrackState.PENDING_BUDGET)
        }
        val errors = (1..7).map { i ->
            TrackEntity(id = "e-$i", title = "Error $i", sizeBytes = 100L, state = TrackState.ERROR)
        }
        val ready = (1..30).map { i ->
            TrackEntity(id = "r-$i", title = "Ready $i", sizeBytes = 100L, state = TrackState.READY)
        }
        trackDao.upsertAll(active + waiting + errors + ready)

        val vm = createViewModel()

        vm.uiState.test {
            val state = awaitMatching { it.activeTotalCount == 20 }
            assertEquals(SyncViewModel.MAX_SYNC_PREVIEW, state.activeTracks.size)
            assertEquals(20, state.activeTotalCount)
            assertEquals(5, state.overflowActiveCount)

            assertEquals(SyncViewModel.MAX_BUCKET_PREVIEW, state.waitingSpaceTracks.size)
            assertEquals(8, state.waitingSpaceTotalCount)

            assertEquals(SyncViewModel.MAX_BUCKET_PREVIEW, state.errorTracks.size)
            assertEquals(7, state.errorTotalCount)

            val allDisplayedIds = (state.activeTracks + state.waitingSpaceTracks + state.errorTracks)
                .map { it.id }
                .toSet()
            assertTrue(allDisplayedIds.none { it.startsWith("r-") })

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deviceStorage availableBytes is not called on download progress ticks`() = runTest {
        trackDao.upsertAll(
            listOf(
                TrackEntity(id = "t1", title = "Downloading", sizeBytes = 1000L, state = TrackState.DOWNLOADING),
            ),
        )
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitMatching { it.availableDiskBytes == 10_000L && it.activeTotalCount == 1 }
            assertEquals(10_000L, initial.availableDiskBytes)
            val callsAfterInit = deviceStorage.availableBytesCalls

            // Emit 10 progress ticks — StatFs (availableBytes) must NOT be called.
            for (step in 1..10) {
                progressFlow.value = listOf(
                    DownloadProgress(
                        trackId = "t1",
                        percent = step * 10f,
                        bytesDownloaded = step * 100L,
                        state = TrackState.DOWNLOADING,
                    ),
                )
                awaitMatching {
                    it.activeTracks.singleOrNull()?.downloadedBytes == step * 100L
                }
            }
            assertEquals(
                "progress ticks must not invoke StatFs / deviceStorage.availableBytes()",
                callsAfterInit,
                deviceStorage.availableBytesCalls,
            )

            // Transitioning to SYNCING must not invoke availableBytes either.
            syncStateFlow.value = SyncState.SYNCING
            awaitMatching { it.syncState == SyncState.SYNCING }
            assertEquals(callsAfterInit, deviceStorage.availableBytesCalls)

            // Completing a track changes observeStoredBytes(), which DOES refresh disk space.
            deviceStorage.available = 8_000L
            trackDao.updateState("t1", TrackState.READY)
            val afterStoredChange = awaitMatching { it.availableDiskBytes == 8_000L }
            assertEquals(8_000L, afterStoredChange.availableDiskBytes)
            assertTrue(deviceStorage.availableBytesCalls > callsAfterInit)
            val callsBeforeIdle = deviceStorage.availableBytesCalls

            // Transitioning SYNCING -> IDLE also refreshes disk space.
            deviceStorage.available = 7_500L
            syncStateFlow.value = SyncState.IDLE
            val afterIdle = awaitMatching { it.availableDiskBytes == 7_500L }
            assertEquals(7_500L, afterIdle.availableDiskBytes)
            assertTrue(deviceStorage.availableBytesCalls > callsBeforeIdle)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a running transfer reads as syncing, not as waiting`() = runTest {
        trackDao.upsertAll(
            listOf(
                TrackEntity(id = "t1", title = "One", sizeBytes = 1000L, state = TrackState.DOWNLOADING),
                TrackEntity(id = "t2", title = "Two", sizeBytes = 1000L, state = TrackState.TO_DOWNLOAD),
            ),
        )
        fun progress(state: TrackState) =
            listOf(DownloadProgress(trackId = "t1", percent = 10f, bytesDownloaded = 100L, state = state))
        val vm = createViewModel()

        vm.uiState.test {
            // Nothing is moving: Room alone says DOWNLOADING, as it does for a paused track.
            awaitMatching { it.activeTotalCount == 2 && it.syncStatus == HubSyncStatus.QUEUED }

            progressFlow.value = progress(TrackState.DOWNLOADING)
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCING }

            // A manual run off the charger is downloading, not waiting for the charger.
            isChargingFlow.value = false
            progressFlow.value = progress(TrackState.TO_DOWNLOAD)
            awaitMatching { it.syncStatus == HubSyncStatus.WAITING_CHARGER }
            progressFlow.value = progress(TrackState.DOWNLOADING)
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCING }

            // The next pass is queued while tracks still download.
            progressFlow.value = progress(TrackState.TO_DOWNLOAD)
            syncStateFlow.value = SyncState.QUEUED
            awaitMatching { it.syncStatus == HubSyncStatus.QUEUED }
            progressFlow.value = progress(TrackState.DOWNLOADING)
            awaitMatching { it.syncStatus == HubSyncStatus.SYNCING }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `syncNow gates manual sync behind KeepOnWatch consent`() = runTest {
        preconditions.unmetered = false
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.consentPrompt == null }

            vm.syncNow()
            awaitMatching { it.consentPrompt == ConsentPrompt.Metered }
            assertEquals(emptyList<Pair<Boolean, Boolean>>(), syncControl.syncNowCalls)

            vm.confirmConsent()
            val cleared = awaitMatching { it.consentPrompt == null }
            assertNull(cleared.consentPrompt)
            assertEquals(listOf(true to false), syncControl.syncNowCalls)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun <T> ReceiveTurbine<T>.awaitMatching(predicate: (T) -> Boolean): T {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    private class CountingDeviceStorage : DeviceStorage {
        var available = 10_000L
        var availableBytesCalls = 0

        override suspend fun availableBytes(): Long {
            availableBytesCalls++
            return available
        }

        override suspend fun totalBytes(): Long = 32_000L
    }

    private class RecordingSyncControl : SyncControl {
        val syncNowCalls = mutableListOf<Pair<Boolean, Boolean>>()

        override suspend fun syncNow(allowMetered: Boolean, allowLowBattery: Boolean) {
            syncNowCalls.add(allowMetered to allowLowBattery)
        }

        override suspend fun scheduleAutomaticOneShot() = Unit
    }

    private class FakePreconditions : SyncPreconditions {
        var unmetered = true
        var warnBeforeManualSync = false

        override fun isUnmetered(): Boolean = unmetered

        override fun shouldWarnBeforeManualSync(): Boolean = warnBeforeManualSync
    }
}
