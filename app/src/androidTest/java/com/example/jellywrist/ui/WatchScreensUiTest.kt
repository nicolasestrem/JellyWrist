package com.example.jellywrist.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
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
import com.example.jellywrist.ui.screens.hub.CollectionSyncStatus
import com.example.jellywrist.ui.screens.hub.HubScreen
import com.example.jellywrist.ui.screens.hub.HubSyncStatus
import com.example.jellywrist.ui.screens.hub.HubUiState
import com.example.jellywrist.ui.screens.hub.PinnedCollectionUi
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
import org.junit.Assert.assertTrue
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
        serverName = "Example Jellyfin",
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

    @Test
    fun hubScreen_showsNoStateBeforeItIsLoaded() {
        setWearContent {
            HubScreen(
                state = HubUiState(),
                playerSnapshot = PlayerUiSnapshot(),
                onTogglePlayPause = {},
                onOpenPlayer = {},
                onCollectionClick = {},
                onOpenBrowse = {},
                onOpenRandomMix = {},
                onOpenSync = {},
                onOpenSettings = {},
            )
        }

        scrollToText(context.getString(R.string.hub_random_mix))
        composeRule.onNodeWithText(context.getString(R.string.hub_random_mix)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.random_mix_off)).assertDoesNotExist()
    }

    @Test
    fun hubScreen_rendersHeroAndPinnedOrder_andQuickActionsWork() {
        var openedPlayer = 0
        var openedBrowse = 0
        var openedRandomMix = 0
        var openedSync = 0
        var openedSettings = 0

        val state = HubUiState(
            isLoaded = true,
            pinnedCollections = listOf(
                PinnedCollectionUi(
                    id = "pl-1",
                    name = "Evening Commute",
                    isLocalRandomMix = false,
                    imageTag = null,
                    status = CollectionSyncStatus.Ready(ready = 18, total = 18),
                ),
                PinnedCollectionUi(
                    id = "local-random-songs",
                    name = "Random mix (100)",
                    isLocalRandomMix = true,
                    imageTag = null,
                    status = CollectionSyncStatus.Downloading(done = 12, total = 100),
                ),
            ),
            randomMixActiveCount = 100,
            usedBytes = 1_610_612_736L,
            quotaBytes = 6L * 1024L * 1024L * 1024L,
            syncStatus = HubSyncStatus.SYNCING,
            baseUrl = "https://jellyfin.example.com",
        )

        setWearContent {
            HubScreen(
                state = state,
                playerSnapshot = activeSnapshot,
                onTogglePlayPause = {},
                onOpenPlayer = { openedPlayer++ },
                onCollectionClick = {},
                onOpenBrowse = { openedBrowse++ },
                onOpenRandomMix = { openedRandomMix++ },
                onOpenSync = { openedSync++ },
                onOpenSettings = { openedSettings++ },
            )
        }

        captureShot("01_hub.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed().performClick()
        assertEquals(1, openedPlayer)

        val playlistBounds = composeRule.onNodeWithText("Evening Commute").getUnclippedBoundsInRoot()
        val randomTitle = context.getString(R.string.random_mix_title)
        val randomBounds = composeRule.onAllNodesWithText(randomTitle).onFirst().getUnclippedBoundsInRoot()
        assertTrue(
            "Selected playlist must appear before random mix",
            playlistBounds.top < randomBounds.top,
        )

        val browseLabel = context.getString(R.string.hub_browse_library)
        scrollToText(browseLabel)
        composeRule.onNodeWithText(browseLabel).performClick()
        assertEquals(1, openedBrowse)

        val randomActionLabel = context.getString(R.string.hub_random_mix)
        val randomBadge = context.resources.getQuantityString(R.plurals.random_mix_tracks_badge, 100, 100)
        scrollToText(randomBadge)
        composeRule.onNode(hasText(randomActionLabel) and hasText(randomBadge)).performClick()
        assertEquals(1, openedRandomMix)

        val syncLabel = context.getString(R.string.hub_storage_sync)
        scrollToText(syncLabel)
        composeRule.onNodeWithText(syncLabel).performClick()
        assertEquals(1, openedSync)

        val settingsLabel = context.getString(R.string.library_nav_settings)
        scrollToText(settingsLabel)
        composeRule.onNodeWithText(settingsLabel).performClick()
        assertEquals(1, openedSettings)
    }

    @Test
    fun browseScreen_showsNowPlayingPillAndThreeCategories() {
        var openedPlayer = 0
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
                playerSnapshot = activeSnapshot,
                onOpenPlayer = { openedPlayer++ },
                onCategoryChange = { selectedCategories.add(it) },
                onRefresh = {},
                onShowMore = {},
                onCollectionClick = { clickedCollections.add(it) },
                onOpenSettings = {},
            )
        }

        captureShot("02_browse.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed().performClick()
        assertEquals(1, openedPlayer)

        val playlistsTab = context.getString(R.string.library_tab_playlists)
        val albumsTab = context.getString(R.string.library_tab_albums)
        val artistsTab = context.getString(R.string.library_tab_artists)
        composeRule.onNodeWithText(playlistsTab).assertIsDisplayed()
        composeRule.onNodeWithText(albumsTab).assertIsDisplayed().performClick()
        composeRule.onNodeWithText(artistsTab).assertIsDisplayed().performClick()
        assertEquals(listOf(BrowseCategory.ALBUMS, BrowseCategory.ARTISTS), selectedCategories)

        composeRule.onNodeWithText("Evening Commute").performClick()
        assertEquals(listOf("pl-1"), clickedCollections)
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
    fun collectionDetailScreen_rendersControlsAndBoundedTracks() {
        var toggledPin = 0
        var played = 0
        var openedPlayer = 0

        val state = CollectionDetailUiState(
            collectionName = "Evening Commute",
            isLocalRandomMix = false,
            pinned = true,
            estimatedBytes = 420_000_000L,
            totalTrackCount = 18,
            readyCount = 12,
            unsupportedCount = 2,
            visibleTracks = listOf(
                TrackRowUi("t1", "Solar Drift", "Aurora Echo", null, TrackState.READY, 0),
                TrackRowUi("t2", "Night Pulse", "Vector", null, TrackState.DOWNLOADING, 1),
            ),
            remainingTrackCount = 0,
            baseUrl = "https://jellyfin.example.com",
        )

        setWearContent {
            CollectionDetailScreen(
                state = state,
                playerSnapshot = activeSnapshot,
                onOpenPlayer = { openedPlayer++ },
                onTogglePinned = { toggledPin++ },
                onConfirmConsent = {},
                onDismissConsent = {},
                onRefresh = {},
                onShowMore = {},
                onPlayCollection = { played++ },
                onTrackClick = {},
                onOpenSettings = {},
            )
        }

        captureShot("04_collection_detail.png")

        composeRule.onNodeWithText("Midnight Signal").assertIsDisplayed().performClick()
        assertEquals(1, openedPlayer)

        val removeLabel = context.getString(R.string.collection_detail_remove)
        scrollToText(removeLabel)
        composeRule.onNodeWithText(removeLabel).performClick()
        assertEquals(1, toggledPin)

        val playLabel = context.getString(R.string.collection_detail_play)
        scrollToText(playLabel)
        composeRule.onNodeWithText(playLabel).performClick()
        assertEquals(1, played)

        scrollToText("Solar Drift")
        composeRule.onNodeWithText("Solar Drift").assertIsDisplayed()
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
