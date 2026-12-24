package com.example.jellywrist.ui.screens.settings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.example.jellywrist.data.auth.AuthSession
import com.example.jellywrist.data.db.SyncLogEntity
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.data.storage.DeviceStorage
import com.example.jellywrist.download.DownloadProgress
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.support.FakeSettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
class SettingsViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var deviceStorage: CountingDeviceStorage
    private lateinit var trackDownloader: CountingDownloader
    private lateinit var storedBytesFlow: MutableStateFlow<Long>
    private lateinit var syncLogFlow: MutableStateFlow<List<SyncLogEntity>>
    private val session = AuthSession(
        baseUrl = "https://jellyfin.example.com",
        accessToken = "test-token",
        userId = "user-1",
        userName = "tester",
        serverId = "server-1",
    )
    private var periodicArmCalls = 0
    private var factoryResetCalls = 0
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        settingsRepository = FakeSettingsRepository()
        deviceStorage = CountingDeviceStorage()
        trackDownloader = CountingDownloader()
        storedBytesFlow = MutableStateFlow(1_073_741_824L) // 1 GiB
        syncLogFlow = MutableStateFlow(emptyList())
        periodicArmCalls = 0
        factoryResetCalls = 0
        events.clear()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = SettingsViewModel(
        settingsRepository = settingsRepository,
        deviceStorage = deviceStorage,
        trackDownloader = trackDownloader,
        storedBytesFlow = storedBytesFlow,
        syncLogFlow = syncLogFlow,
        sessionProvider = { session },
        schedulePeriodicAction = { periodicArmCalls++ },
        factoryResetAction = {
            factoryResetCalls++
            events.add("factoryReset")
        },
    )

    @Test
    fun `signOut invokes factoryResetAction before onComplete and clears signingOut`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val vm = SettingsViewModel(
            settingsRepository = settingsRepository,
            deviceStorage = deviceStorage,
            trackDownloader = trackDownloader,
            storedBytesFlow = storedBytesFlow,
            syncLogFlow = syncLogFlow,
            sessionProvider = { session },
            schedulePeriodicAction = { periodicArmCalls++ },
            factoryResetAction = {
                gate.await()
                factoryResetCalls++
                events.add("factoryReset")
            },
        )

        vm.uiState.test {
            awaitMatching { it.serverUrl == session.baseUrl && !it.signingOut }

            vm.signOut { events.add("onComplete") }
            val signingOutState = awaitMatching { it.signingOut }
            assertTrue(signingOutState.signingOut)
            assertEquals(emptyList<String>(), events)

            gate.complete(Unit)
            val done = awaitMatching { !it.signingOut }
            assertFalse(done.signingOut)
            assertEquals(1, factoryResetCalls)
            assertEquals(listOf("factoryReset", "onComplete"), events)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the account card gets the user name and the address signed in to`() = runTest {
        createViewModel().uiState.test {
            val state = awaitMatching { it.userName != null }
            assertEquals("tester", state.userName)
            assertEquals("https://jellyfin.example.com", state.serverUrl)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cyclePeriodicity advances through steps and wraps around`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.settings.periodicityHours == 24 }

            val expectedOrder = listOf(48, 168, 6, 12, 24)
            expectedOrder.forEachIndexed { idx, expectedHours ->
                vm.cyclePeriodicity()
                val updated = awaitMatching { it.settings.periodicityHours == expectedHours }
                assertEquals(expectedHours, updated.settings.periodicityHours)
                assertEquals(idx + 1, periodicArmCalls)
            }

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setQuotaBytes clamps between MIN_QUOTA_BYTES and available plus used`() = runTest {
        // used = 1 GiB, available = 4 GiB => maxQuota = 5 GiB
        deviceStorage.available = 4L * 1_073_741_824L
        trackDownloader.used = 1_073_741_824L
        val vm = createViewModel()

        vm.uiState.test {
            awaitMatching { it.usedBytes == 1_073_741_824L }

            vm.setQuotaBytes(100L)
            val clampedMin = awaitMatching { it.settings.quotaBytes == SettingsViewModel.MIN_QUOTA_BYTES }
            assertEquals(SettingsViewModel.MIN_QUOTA_BYTES, clampedMin.settings.quotaBytes)

            val expectedMax = deviceStorage.available + 1_073_741_824L
            vm.setQuotaBytes(100L * 1_073_741_824L)
            val clampedMax = awaitMatching { it.settings.quotaBytes == expectedMax }
            assertEquals(expectedMax, clampedMax.settings.quotaBytes)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `storage metrics do not re-query StatFs on unrelated settings or sync log changes`() = runTest {
        val vm = createViewModel()

        vm.uiState.test {
            val initial = awaitMatching {
                it.usedBytes == 1_073_741_824L && it.availableDiskBytes == 4_000_000_000L
            }
            assertEquals(4_000_000_000L, initial.availableDiskBytes)
            val availCalls = deviceStorage.availableBytesCalls
            val totalCalls = deviceStorage.totalBytesCalls
            val usedCalls = trackDownloader.usedBytesCalls

            // Toggle settings and update sync log: storage metrics must NOT be re-queried.
            vm.setRequiresCharging(true)
            awaitMatching { it.settings.requiresCharging }

            vm.setUnmeteredOnly(true)
            awaitMatching { it.settings.unmeteredOnly }

            syncLogFlow.value = listOf(
                SyncLogEntity(id = 1L, startedAtEpochMs = 1000L, outcome = SyncOutcome.SUCCESS, added = 2),
            )
            awaitMatching { it.syncLog.size == 1 }

            assertEquals(availCalls, deviceStorage.availableBytesCalls)
            assertEquals(totalCalls, deviceStorage.totalBytesCalls)
            assertEquals(usedCalls, trackDownloader.usedBytesCalls)

            // Changing storedBytesFlow DOES trigger a fresh storage query.
            deviceStorage.available = 3_500_000_000L
            storedBytesFlow.value = 1_500_000_000L
            val refreshed = awaitMatching { it.usedBytes == 1_500_000_000L }
            assertEquals(3_500_000_000L, refreshed.availableDiskBytes)
            assertTrue(deviceStorage.availableBytesCalls > availCalls)
            assertTrue(trackDownloader.usedBytesCalls > usedCalls)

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
        var available = 4_000_000_000L
        var total = 16_000_000_000L
        var availableBytesCalls = 0
        var totalBytesCalls = 0

        override suspend fun availableBytes(): Long {
            availableBytesCalls++
            return available
        }

        override suspend fun totalBytes(): Long {
            totalBytesCalls++
            return total
        }
    }

    private class CountingDownloader : TrackDownloader {
        var used = 0L
        var usedBytesCalls = 0

        override suspend fun enqueue(trackIds: List<String>) = Unit

        override suspend fun remove(trackIds: List<String>) = Unit

        override fun observeProgress(): Flow<List<DownloadProgress>> = MutableStateFlow(emptyList())

        override suspend fun usedBytes(): Long {
            usedBytesCalls++
            return used
        }

        override suspend fun hasOutstandingWork(): Boolean = false

        override suspend fun pauseAll() = Unit

        override suspend fun resumeAll() = Unit
    }
}
