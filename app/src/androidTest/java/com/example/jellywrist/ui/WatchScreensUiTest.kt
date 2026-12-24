package com.example.jellywrist.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.wear.compose.material3.AppScaffold
import com.example.jellywrist.R
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.settings.SyncSettings
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.sync.SyncState
import com.example.jellywrist.ui.screens.browse.BrowseCategory
import com.example.jellywrist.ui.screens.browse.BrowseScreen
import com.example.jellywrist.ui.screens.browse.BrowseUiState
import com.example.jellywrist.ui.screens.browse.CollectionItemUi
import com.example.jellywrist.ui.screens.browse.CollectionSyncStatus
import com.example.jellywrist.ui.screens.hub.HubScreen
import com.example.jellywrist.ui.screens.hub.HubSyncStatus
import com.example.jellywrist.ui.screens.hub.HubUiState
import com.example.jellywrist.ui.screens.library.CollectionDetailScreen
import com.example.jellywrist.ui.screens.library.CollectionDetailUiState
import com.example.jellywrist.ui.screens.library.TrackRowUi
import com.example.jellywrist.ui.screens.player.PlayerScreen
import com.example.jellywrist.ui.screens.random.RandomMixScreen
import com.example.jellywrist.ui.screens.random.RandomMixUiState
import com.example.jellywrist.ui.screens.random.RandomTrackPreviewUi
import com.example.jellywrist.ui.screens.settings.SettingsLogScreen
import com.example.jellywrist.ui.screens.settings.SettingsScreen
import com.example.jellywrist.ui.screens.settings.SettingsStorageScreen
import com.example.jellywrist.ui.screens.settings.SettingsUiState
import com.example.jellywrist.ui.screens.settings.SyncLogEntry
import com.example.jellywrist.ui.screens.sync.SyncScreen
import com.example.jellywrist.ui.screens.sync.SyncTrackUi
import com.example.jellywrist.ui.screens.sync.SyncUiState
import com.example.jellywrist.ui.theme.JellyWristTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class WatchScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun wakeWatchScreen() {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent KEYCODE_WAKEUP")
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val activeSnapshot = PlayerUiSnapshot(
        title = "Midnight Signal",
        artist = "Synth Collective",
        artworkUri = null,
        isPlaying = true,
        durationMs = 210_000L,
        shuffle = false,
        repeatMode = Player.REPEAT_MODE_OFF,
        hasQueue = true,
    )

    private fun sampleSettingsState() = SettingsUiState(
        settings = SyncSettings.DEFAULT,
        usedBytes = 1_610_612_736L,
        availableDiskBytes = 13_421_772_800L,
        totalDiskBytes = 32L * 1024L * 1024L * 1024L,
        serverUrl = "https://jellyfin.example.com",
        userName = "alex",
        syncLog = listOf(
            SyncLogEntry(
                id = 1L,
                startedAtEpochMs = 1_700_000_000_000L,
                finishedAtEpochMs = 1_700_000_060_000L,
                added = 12,
                removed = 2,
                failed = 0,
                deferredForBudget = 0,
                outcome = SyncOutcome.SUCCESS,
                message = null,
            ),
            SyncLogEntry(
                id = 2L,
                startedAtEpochMs = 1_699_990_000_000L,
                finishedAtEpochMs = 1_699_990_030_000L,
                added = 4,
                removed = 0,
                failed = 0,
                deferredForBudget = 3,
                outcome = SyncOutcome.PARTIAL,
                message = null,
            ),
        ),
    )

    private fun setWearContent(content: @Composable () -> Unit) {
        composeRule.setContent {
            JellyWristTheme {
                AppScaffold {
                    content()
                }
            }
        }
    }

    private fun captureShot(fileName: String) {
        composeRule.waitForIdle()
        Thread.sleep(250)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val baseDir = context.externalCacheDir ?: context.cacheDir
        val outDir = File(baseDir, "ui_shots").apply { mkdirs() }
        val localFile = File(outDir, fileName)
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        val mkPfd = instrumentation.uiAutomation.executeShellCommand("mkdir -p /data/local/tmp/jw_shots")
        ParcelFileDescriptor.AutoCloseInputStream(mkPfd).use { it.readBytes() }
        val cpPfd = instrumentation.uiAutomation.executeShellCommand(
            "cp ${localFile.absolutePath} /data/local/tmp/jw_shots/$fileName",
        )
        ParcelFileDescriptor.AutoCloseInputStream(cpPfd).use { it.readBytes() }
    }

    private fun scrollToText(text: String) {
        repeat(10) {
            val nodes = composeRule.onAllNodesWithText(text, substring = false).fetchSemanticsNodes()
            if (nodes.isNotEmpty()) {
                val displayed = try {
                    composeRule.onAllNodesWithText(text, substring = false).onFirst().assertIsDisplayed()
                    true
                } catch (_: Throwable) {
                    false
                }
                if (displayed) return
            }
            composeRule.onRoot().performTouchInput {
                swipeUp(
                    startY = height * 0.7f,
                    endY = height * 0.3f,
                    durationMillis = 350,
                )
            }
            composeRule.waitForIdle()
        }
    }

    private fun scrollToContentDescription(description: String) {
        repeat(10) {
            val nodes = composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes()
            if (nodes.isNotEmpty()) {
                val displayed = try {
                    composeRule.onNodeWithContentDescription(description).assertIsDisplayed()
                    true
                } catch (_: Throwable) {
                    false
                }
                if (displayed) return
            }
            composeRule.onRoot().performTouchInput {
                swipeUp(
                    startY = height * 0.7f,
                    endY = height * 0.3f,
                    durationMillis = 350,
                )
            }
            composeRule.waitForIdle()
        }
    }

    private fun tapDescription(description: String) {
        composeRule.onNodeWithContentDescription(description).assertIsDisplayed().performClick()
    }

    @Test
    fun hubScreen_saysNothingAboutMusicBeforeItIsLoaded() {
        setWearContent {
            HubScreen(
                state = HubUiState(),
                playerSnapshot = PlayerUiSnapshot(),
                onTogglePlayPause = {},
                onOpenPlayer = {},
                onOpenBrowse = {},
                onOpenRandomMix = {},
                onOpenSync = {},
                onOpenSettings = {},
            )
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.hub_browse_library)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.hub_get_started_title)).assertDoesNotExist()
    }

    @Test
    fun hubScreen_showsCurrentTrackAndOpensEveryDestination() {
        val opened = mutableListOf<String>()

        setWearContent {
            HubScreen(
                state = HubUiState(isLoaded = true, hasMusicOnWatch = true, syncStatus = HubSyncStatus.SYNCING),
                playerSnapshot = activeSnapshot,
                onTogglePlayPause = { opened += "pause" },
                onOpenPlayer = { opened += "player" },
                onOpenBrowse = { opened += "browse" },
                onOpenRandomMix = { opened += "mix" },
                onOpenSync = { opened += "sync" },
                onOpenSettings = { opened += "settings" },
            )
        }

        captureShot("01_hub.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed().performClick()
        tapDescription(context.getString(R.string.player_pause))
        tapDescription(context.getString(R.string.hub_browse_library))
        tapDescription(context.getString(R.string.random_mix_title))
        tapDescription(
            "${context.getString(R.string.hub_storage_sync)}, ${context.getString(R.string.downloads_syncing)}",
        )
        tapDescription(context.getString(R.string.library_nav_settings))
        assertEquals(listOf("player", "pause", "browse", "mix", "sync", "settings"), opened)
    }

    @Test
    fun browseScreen_showsThreeCategoriesAndOpensCollections() {
        val selectedCategories = mutableListOf<BrowseCategory>()
        val clickedCollections = mutableListOf<String>()

        val state = BrowseUiState(
            selectedCategory = BrowseCategory.PLAYLISTS,
            items = listOf(
                CollectionItemUi(
                    id = "pl-1",
                    name = "Evening Commute",
                    isLocalRandomMix = false,
                    imageTag = null,
                    estimatedBytes = 420_000_000L,
                    trackCount = 18,
                    pinned = true,
                    status = CollectionSyncStatus.Ready(ready = 18, total = 18),
                ),
                CollectionItemUi(
                    id = "pl-2",
                    name = "Weekend Roadtrip",
                    isLocalRandomMix = false,
                    imageTag = null,
                    estimatedBytes = 610_000_000L,
                    trackCount = 24,
                    pinned = false,
                ),
            ),
            remainingCount = 0,
            isLoading = false,
            error = null,
            baseUrl = "https://jellyfin.example.com",
        )

        setWearContent {
            BrowseScreen(
                state = state,
                onCategoryChange = { selectedCategories.add(it) },
                onRefresh = {},
                onShowMore = {},
                onCollectionClick = { clickedCollections.add(it) },
                onOpenSettings = {},
            )
        }

        captureShot("02_browse.png")

        composeRule.onNodeWithContentDescription(context.getString(R.string.library_tab_playlists)).assertIsSelected()
        tapDescription(context.getString(R.string.library_tab_albums))
        tapDescription(context.getString(R.string.library_tab_artists))
        assertEquals(listOf(BrowseCategory.ALBUMS, BrowseCategory.ARTISTS), selectedCategories)

        composeRule.onNodeWithText("Evening Commute").performClick()
        assertEquals(listOf("pl-1"), clickedCollections)
    }

    @Test
    fun browseScreen_keepsItsPositionWhenComingBack() {
        val items = (1..20).map { i ->
            CollectionItemUi("pl-$i", "Playlist $i", false, null, 0L, i, pinned = false)
        }
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            JellyWristTheme {
                AppScaffold {
                    BrowseScreen(
                        state = BrowseUiState(items = items),
                        onCategoryChange = {},
                        onRefresh = {},
                        onShowMore = {},
                        onCollectionClick = {},
                        onOpenSettings = {},
                    )
                }
            }
        }

        scrollToText("Playlist 8")
        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithText("Playlist 8").assertIsDisplayed()
    }

    @Test
    fun randomMixScreen_enforcesMax200PresetsAndActions() {
        var syncedCount = 0
        var playedCount = 0
        var removedCount = 0
        val selectedPresets = mutableListOf<Int>()

        val state = RandomMixUiState(
            selectedCount = 100,
            hasActiveMix = true,
            activeTrackCount = 100,
            estimatedBytes = 943_718_400L,
            readyCount = 42,
            previewTracks = listOf(
                RandomTrackPreviewUi("t1", "Solar Drift", "Aurora Echo", null, TrackState.READY),
                RandomTrackPreviewUi("t2", "Night Pulse", "Vector", null, TrackState.DOWNLOADING),
            ),
            totalTrackCount = 100,
            baseUrl = "https://jellyfin.example.com",
        )

        setWearContent {
            RandomMixScreen(
                state = state,
                playerSnapshot = activeSnapshot,
                onOpenPlayer = {},
                onSelectCount = { selectedPresets.add(it) },
                onSyncMix = { syncedCount++ },
                onConfirmConsent = {},
                onDismissConsent = {},
                onPlayMix = { playedCount++ },
                onRemoveMix = { removedCount++ },
                onViewAllTracks = {},
                onOpenSettings = {},
            )
        }

        captureShot("03_random_mix.png")

        listOf("50", "100", "150", "200").forEach { preset ->
            scrollToText(preset)
            composeRule.onNodeWithText(preset).assertIsDisplayed()
        }
        composeRule.onNodeWithText("500").assertDoesNotExist()

        composeRule.onNodeWithText("150").performClick()
        assertEquals(listOf(150), selectedPresets)

        val reshuffle = context.getString(R.string.random_mix_reshuffle)
        scrollToText(reshuffle)
        composeRule.onNodeWithText(reshuffle).performClick()
        assertEquals(1, syncedCount)

        val playMix = context.getString(R.string.random_mix_play)
        scrollToText(playMix)
        composeRule.onNodeWithText(playMix).performClick()
        assertEquals(1, playedCount)

        val removeMix = context.getString(R.string.random_mix_remove)
        scrollToText(removeMix)
        composeRule.onNodeWithText(removeMix).performClick()
        assertEquals(1, removedCount)
    }

    @Test
    fun collectionDetailScreen_playsShufflesAndListsTracks() {
        var toggledPin = 0
        var played = 0
        var shuffled = 0
        val clickedTracks = mutableListOf<Int>()

        val state = CollectionDetailUiState(
            collectionName = "Evening Commute",
            isLocalRandomMix = false,
            pinned = true,
            estimatedBytes = 420_000_000L,
            totalTrackCount = 18,
            readyCount = 12,
            visibleTracks = listOf(
                TrackRowUi("t1", "Solar Drift", "Aurora Echo", 200_000L, TrackState.READY, 0),
                TrackRowUi("t2", "Night Pulse", "Vector", 180_000L, TrackState.DOWNLOADING, 1),
            ),
            remainingTrackCount = 0,
            baseUrl = "https://jellyfin.example.com",
        )

        setWearContent {
            CollectionDetailScreen(
                state = state,
                currentTrackId = "t1",
                onTogglePinned = { toggledPin++ },
                onConfirmConsent = {},
                onDismissConsent = {},
                onRefresh = {},
                onShowMore = {},
                onPlayCollection = { played++ },
                onShuffleCollection = { shuffled++ },
                onTrackClick = { clickedTracks.add(it) },
                onOpenSettings = {},
            )
        }

        captureShot("04_collection_detail.png")

        tapDescription(context.getString(R.string.collection_detail_play))
        tapDescription(context.getString(R.string.player_shuffle))
        assertEquals(1, played)
        assertEquals(1, shuffled)

        scrollToText("Solar Drift")
        composeRule.onNodeWithText("Solar Drift").assertIsDisplayed().performClick()
        assertEquals(listOf(0), clickedTracks)
        composeRule.onNodeWithText("Night Pulse").assertIsNotEnabled()
        assertEquals(0, toggledPin)
    }

    @Test
    fun collectionDetailScreen_asksBeforeRemoving() {
        var toggledPin = 0

        setWearContent {
            CollectionDetailScreen(
                state = CollectionDetailUiState(collectionName = "Mix", pinned = true, totalTrackCount = 1, readyCount = 1),
                currentTrackId = null,
                onTogglePinned = { toggledPin++ },
                onConfirmConsent = {},
                onDismissConsent = {},
                onRefresh = {},
                onShowMore = {},
                onPlayCollection = {},
                onShuffleCollection = {},
                onTrackClick = {},
                onOpenSettings = {},
            )
        }

        tapDescription(context.getString(R.string.collection_detail_remove))
        composeRule.onNodeWithText(context.getString(R.string.collection_detail_remove_confirm_title))
            .assertIsDisplayed()
        assertEquals(0, toggledPin)
    }

    @Test
    fun syncScreen_rendersSummaryAndActiveQueue_withoutReadyList() {
        var syncedNow = 0

        val state = SyncUiState(
            usedBytes = 1_610_612_736L,
            quotaBytes = 6L * 1024L * 1024L * 1024L,
            availableDiskBytes = 13_421_772_800L,
            syncState = SyncState.IDLE,
            syncStatus = HubSyncStatus.QUEUED,
            activeTracks = listOf(
                SyncTrackUi("t1", "Solar Drift", "Aurora Echo", TrackState.DOWNLOADING, 4_000_000L, 45f),
                SyncTrackUi("t2", "Night Pulse", "Vector", TrackState.TO_DOWNLOAD, 0L, 0f),
            ),
            activeTotalCount = 18,
            overflowActiveCount = 3,
            waitingSpaceTotalCount = 0,
            errorTotalCount = 0,
        )

        setWearContent {
            SyncScreen(
                state = state,
                playerSnapshot = activeSnapshot,
                onOpenPlayer = {},
                onSyncNow = { syncedNow++ },
                onConfirmConsent = {},
                onDismissConsent = {},
                onOpenStorageSettings = {},
                onOpenSyncLog = {},
            )
        }

        captureShot("05_sync.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed()
        composeRule.onNodeWithText("Ready (", substring = true).assertDoesNotExist()

        val syncNowLabel = context.getString(R.string.downloads_sync_button)
        scrollToText(syncNowLabel)
        composeRule.onNodeWithText(syncNowLabel).performClick()
        assertEquals(1, syncedNow)

        scrollToText("Solar Drift")
        composeRule.onNodeWithText("Solar Drift").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersTogglesAndNavigationRows() {
        var chargingChanges = 0
        var unmeteredChanges = 0

        setWearContent {
            SettingsScreen(
                state = sampleSettingsState(),
                playerSnapshot = activeSnapshot,
                onOpenPlayer = {},
                onRequiresChargingChange = { chargingChanges++ },
                onUnmeteredOnlyChange = { unmeteredChanges++ },
                onCyclePeriodicity = {},
                onOpenStorage = {},
                onOpenSyncLog = {},
                onSignOut = {},
            )
        }
        captureShot("06_settings.png")

        val chargingText = context.getString(R.string.settings_charging_only)
        scrollToText(chargingText)
        composeRule.onNodeWithText(chargingText).assertIsDisplayed().performClick()
        assertEquals(1, chargingChanges)

        val wifiText = context.getString(R.string.settings_unmetered_only)
        scrollToText(wifiText)
        composeRule.onNodeWithText(wifiText).assertIsDisplayed().performClick()
        assertEquals(1, unmeteredChanges)
    }

    @Test
    fun settingsStorageScreen_rendersGaugeAndQuotaStepper() {
        var quotaUpdates = 0

        setWearContent {
            SettingsStorageScreen(
                state = sampleSettingsState(),
                playerSnapshot = PlayerUiSnapshot(),
                onOpenPlayer = {},
                onQuotaChange = { quotaUpdates++ },
            )
        }
        captureShot("07_settings_storage.png")

        composeRule.onNodeWithText(context.getString(R.string.settings_used_label)).assertIsDisplayed()
        val increaseDesc = context.getString(R.string.settings_increase_quota)
        scrollToContentDescription(increaseDesc)
        composeRule.onNodeWithContentDescription(increaseDesc).performClick()
        assertEquals(1, quotaUpdates)
    }

    @Test
    fun settingsLogScreen_rendersSyncEntries() {
        setWearContent {
            SettingsLogScreen(
                state = sampleSettingsState(),
                playerSnapshot = PlayerUiSnapshot(),
                onOpenPlayer = {},
            )
        }
        captureShot("08_settings_log.png")

        composeRule.onNodeWithText(context.getString(R.string.settings_log_outcome_success), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun playerScreen_rendersPlaybackControls() {
        var playPauseTaps = 0
        var nextTaps = 0

        setWearContent {
            PlayerScreen(
                snapshot = activeSnapshot,
                positionMs = { 65_000L },
                onTogglePlayPause = { playPauseTaps++ },
                onNext = { nextTaps++ },
                onPrevious = {},
                onToggleShuffle = {},
                onCycleRepeat = {},
                onRotaryDelta = {},
                onSeekTo = {},
                onOpenBrowse = {},
                onOpenRandomMix = {},
            )
        }
        captureShot("09_player.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_pause)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_next)).performClick()
        assertEquals(1, playPauseTaps)
        assertEquals(1, nextTaps)
    }

    @Test
    fun playerScreen_emptyStateOffersBrowseAndRandomMixNavigation() {
        var openBrowseTaps = 0
        var openRandomTaps = 0

        setWearContent {
            PlayerScreen(
                snapshot = PlayerUiSnapshot(),
                positionMs = { 65_000L },
                onTogglePlayPause = {},
                onNext = {},
                onPrevious = {},
                onToggleShuffle = {},
                onCycleRepeat = {},
                onRotaryDelta = {},
                onSeekTo = {},
                onOpenBrowse = { openBrowseTaps++ },
                onOpenRandomMix = { openRandomTaps++ },
            )
        }

        composeRule.onNodeWithText(context.getString(R.string.player_open_browse)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.player_open_random_mix)).performClick()
        assertEquals(1, openBrowseTaps)
        assertEquals(1, openRandomTaps)
    }
}
