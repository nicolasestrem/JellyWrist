package com.example.jellywrist.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.example.jellywrist.R
import com.example.jellywrist.data.db.CollectionDao
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.playback.QueueStore
import com.example.jellywrist.ui.MainActivity
import com.example.jellywrist.ui.nav.JellyRoutes
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Resume playback" tile (PLAN.md §6 — Wear OS extras).
 *
 * Shows the active playback collection (from [QueueStore.load]) or falls back to the most
 * recently synced pinned collection in Room, localizing the random-mix label.
 */
@AndroidEntryPoint
class JellyTile : TileService() {

    @Inject lateinit var collectionDao: CollectionDao
    @Inject lateinit var queueStore: QueueStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> {
        val future = SettableFuture.create<TileBuilders.Tile>()
        scope.launch {
            try {
                val lastCollectionId = runCatching { queueStore.load()?.lastCollectionId }.getOrNull()
                val pinned = collectionDao.pinned()
                val subtitle = resolveTileSubtitle(
                    lastCollectionId = lastCollectionId,
                    pinnedCollections = pinned,
                    randomMixLabel = getString(R.string.random_mix_title),
                    emptyLabel = getString(R.string.tile_no_collection),
                )
                future.set(buildTile(subtitle))
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (_: Exception) {
                future.set(buildTile(getString(R.string.tile_no_collection)))
            }
        }
        return future
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(
            ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION).build(),
        )

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun buildTile(subtitle: String): TileBuilders.Tile {
        val layout = LayoutElementBuilders.Layout.Builder()
            .setRoot(tileLayout(subtitle))
            .build()
        return TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder().setLayout(layout).build(),
                    )
                    .build(),
            )
            .setFreshnessIntervalMillis(FRESHNESS_MS)
            .build()
    }

    /** Centered column: title + collection label, clickable to open the player screen. */
    private fun tileLayout(subtitle: String): LayoutElementBuilders.LayoutElement {
        val openApp = ModifiersBuilders.Clickable.Builder()
            .setId(CLICK_ID)
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MAIN_ACTIVITY_CLASS)
                            .addKeyToExtraMapping(
                                MainActivity.EXTRA_DESTINATION,
                                ActionBuilders.AndroidStringExtra.Builder()
                                    .setValue(JellyRoutes.PLAYER)
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(openApp).build())
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(getString(R.string.tile_resume_title))
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setColor(argb(COLOR_TITLE))
                                    .build(),
                            )
                            .build(),
                    )
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(subtitle)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setColor(argb(COLOR_SUBTITLE))
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()
    }

    companion object {
        const val RESOURCES_VERSION = "1"
        const val CLICK_ID = "open_player"
        val MAIN_ACTIVITY_CLASS: String = MainActivity::class.java.name
        const val FRESHNESS_MS = 60L * 60L * 1000L
        const val COLOR_TITLE = 0xFFFFFFFF.toInt()
        const val COLOR_SUBTITLE = 0xFFB0B0C0.toInt()

        /**
         * Pure subtitle resolver for [JellyTile]: prefers the persisted playback collection
         * when still pinned, otherwise falls back to the most recently synced pinned collection,
         * localizing the local-only random mix name.
         */
        internal fun resolveTileSubtitle(
            lastCollectionId: String?,
            pinnedCollections: List<CollectionEntity>,
            randomMixLabel: String,
            emptyLabel: String,
        ): String {
            val target = lastCollectionId?.let { id -> pinnedCollections.firstOrNull { it.id == id } }
                ?: pinnedCollections.maxByOrNull { it.lastSyncAtEpochMs ?: 0L }
            return when {
                target == null -> emptyLabel
                target.localOnly -> randomMixLabel
                else -> target.name
            }
        }
    }
}
