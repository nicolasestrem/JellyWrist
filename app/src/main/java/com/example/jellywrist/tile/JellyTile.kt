package com.example.jellywrist.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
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
import com.example.jellywrist.data.repo.AuthRepository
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

/** What the tile shows. */
internal sealed interface TileContent {
    /** No session: the only useful action is signing in (quality guideline WO-V9, DEC-020). */
    data object SignIn : TileContent

    data class Resume(val subtitle: String) : TileContent
}

/**
 * "Resume playback" tile (PLAN.md §6 — Wear OS extras).
 *
 * Shows the active playback collection (from [QueueStore.load]) or falls back to the most
 * recently synced pinned collection in Room, localizing the random-mix label. Without a
 * session it prompts to sign in; `JellyWristApp` refreshes it on sign-in and sign-out.
 */
@AndroidEntryPoint
class JellyTile : TileService() {

    @Inject lateinit var collectionDao: CollectionDao
    @Inject lateinit var queueStore: QueueStore
    @Inject lateinit var authRepository: AuthRepository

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
                val signedIn = authRepository.awaitSession() != null
                future.set(buildTile(resolveTileContent(signedIn, subtitle)))
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (_: Exception) {
                future.set(buildTile(TileContent.Resume(getString(R.string.tile_no_collection))))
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

    private fun buildTile(content: TileContent): TileBuilders.Tile {
        val layout = LayoutElementBuilders.Layout.Builder()
            .setRoot(
                when (content) {
                    TileContent.SignIn -> signInLayout()
                    is TileContent.Resume -> resumeLayout(content.subtitle)
                },
            )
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
    private fun resumeLayout(subtitle: String): LayoutElementBuilders.LayoutElement =
        tileLayout(
            openAppClickable(JellyRoutes.PLAYER),
            text(getString(R.string.tile_resume_title), COLOR_TITLE),
            text(subtitle, COLOR_SUBTITLE),
        )

    /** Centered column: message + button. The whole tile opens the app, which starts at sign-in. */
    private fun signInLayout(): LayoutElementBuilders.LayoutElement =
        tileLayout(
            openAppClickable(destination = null),
            text(getString(R.string.tile_signed_out), COLOR_TITLE),
            LayoutElementBuilders.Spacer.Builder().setHeight(dp(12f)).build(),
            LayoutElementBuilders.Box.Builder()
                .setWidth(dp(SIGN_IN_BUTTON_WIDTH_DP))
                .setHeight(dp(SIGN_IN_BUTTON_HEIGHT_DP))
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(argb(COLOR_BUTTON))
                                .setCorner(
                                    ModifiersBuilders.Corner.Builder()
                                        .setRadius(dp(SIGN_IN_BUTTON_HEIGHT_DP / 2))
                                        .build(),
                                )
                                .build(),
                        )
                        .build(),
                )
                .addContent(text(getString(R.string.tile_sign_in), COLOR_TITLE))
                .build(),
        )

    private fun text(value: String, color: Int): LayoutElementBuilders.LayoutElement =
        LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setMaxLines(2)
            .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setColor(argb(color)).build())
            .build()

    /** Opens the app, on [destination] when given. */
    private fun openAppClickable(destination: String?): ModifiersBuilders.Clickable {
        val activity = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(packageName)
            .setClassName(MAIN_ACTIVITY_CLASS)
        if (destination != null) {
            activity.addKeyToExtraMapping(
                MainActivity.EXTRA_DESTINATION,
                ActionBuilders.AndroidStringExtra.Builder().setValue(destination).build(),
            )
        }
        return ModifiersBuilders.Clickable.Builder()
            .setId(CLICK_ID)
            .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity.build()).build())
            .build()
    }

    private fun tileLayout(
        clickable: ModifiersBuilders.Clickable,
        vararg content: LayoutElementBuilders.LayoutElement,
    ): LayoutElementBuilders.LayoutElement =
        LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(clickable)
                    .setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(TILE_PADDING_DP)).build())
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .apply { content.forEach { addContent(it) } }
                    .build(),
            )
            .build()

    companion object {
        const val RESOURCES_VERSION = "1"
        const val CLICK_ID = "open_player"
        val MAIN_ACTIVITY_CLASS: String = MainActivity::class.java.name
        const val FRESHNESS_MS = 60L * 60L * 1000L
        const val COLOR_TITLE = 0xFFFFFFFF.toInt()
        const val COLOR_SUBTITLE = 0xFFB0B0C0.toInt()

        /** Aurora violet, darkened so the white label keeps a 4.5:1 contrast. */
        const val COLOR_BUTTON = 0xFF7C3AED.toInt()
        const val TILE_PADDING_DP = 16f
        const val SIGN_IN_BUTTON_WIDTH_DP = 120f
        const val SIGN_IN_BUTTON_HEIGHT_DP = 48f

        /** Signed-out always wins: a leftover queue or collection must not hide the prompt. */
        internal fun resolveTileContent(signedIn: Boolean, subtitle: String): TileContent =
            if (signedIn) TileContent.Resume(subtitle) else TileContent.SignIn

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
