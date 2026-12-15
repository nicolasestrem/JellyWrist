package com.example.jellywrist.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.ConsentDialog
import com.example.jellywrist.ui.components.JellyImage
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.TrackStatusIcon
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.error.UiAction
import com.example.jellywrist.ui.theme.auroraGradient
import com.example.jellywrist.ui.theme.auroraScrimBottom

/**
 * Collection detail screen:
 * - `NowPlayingPill` when playback queue is active
 * - Hero cover art (with `crossfade = true`), localized title for local mix, sizing & status
 * - Primary Keep/Remove action via `KeepOnWatchCoordinator` + `ConsentDialog`
 * - Play button when `readyCount > 0`
 * - Collection-level unsupported-codec notice
 * - Bounded track list (`30` initially + `"Show more"`)
 */
@Composable
fun CollectionDetailScreen(
    state: CollectionDetailUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onTogglePinned: () -> Unit,
    onConfirmConsent: () -> Unit,
    onDismissConsent: () -> Unit,
    onRefresh: () -> Unit,
    onShowMore: () -> Unit,
    onPlayCollection: () -> Unit,
    onTrackClick: (index: Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()
    val displayTitle = if (state.isLocalRandomMix) {
        stringResource(R.string.random_mix_title)
    } else {
        state.collectionName
    }

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "detail_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Hero cover + title + size + status line
        item(key = "detail_hero", contentType = "hero_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .transformedHeight(this, transformationSpec),
            ) {
                val heroId = state.heroTrackId
                val heroTag = state.heroImageTag
                if (heroId != null && heroTag != null) {
                    JellyImage(
                        itemId = heroId,
                        baseUrl = state.baseUrl,
                        imageTag = heroTag,
                        sizeDp = 160.dp,
                        crossfade = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(auroraGradient()),
                    )
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(34.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(auroraScrimBottom()),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.collection_detail_size,
                            state.totalTrackCount,
                            formatBytes(state.estimatedBytes),
                            state.totalTrackCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.pinned && state.totalTrackCount > 0) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.status_ready_fraction,
                                state.readyCount,
                                state.readyCount,
                                state.totalTrackCount,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Primary action: Keep on watch / Remove from watch
        item(key = "detail_keep_toggle", contentType = "keep_toggle") {
            WatchRow(
                label = stringResource(
                    if (state.pinned) R.string.collection_detail_remove else R.string.collection_detail_keep,
                ),
                leadingIcon = if (state.pinned) Icons.Rounded.Check else Icons.Rounded.PushPin,
                style = if (state.pinned) WatchRowStyle.Tonal else WatchRowStyle.Primary,
                onClick = onTogglePinned,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Play collection CTA when playable tracks exist
        if (state.readyCount > 0) {
            item(key = "detail_play", contentType = "play_button") {
                WatchRow(
                    label = stringResource(R.string.collection_detail_play),
                    leadingIcon = Icons.Rounded.PlayArrow,
                    style = if (state.pinned) WatchRowStyle.Primary else WatchRowStyle.Tonal,
                    onClick = onPlayCollection,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Collection-level unsupported-codec notice
        if (state.unsupportedCount > 0) {
            item(key = "detail_unsupported_notice", contentType = "notice_card") {
                WatchRow(
                    label = pluralStringResource(
                        R.plurals.collection_detail_unsupported_notice,
                        state.unsupportedCount,
                        state.unsupportedCount,
                    ),
                    leadingIcon = Icons.Rounded.Warning,
                    style = WatchRowStyle.Outlined,
                    enabled = false,
                    onClick = {},
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Classified refresh error banner (no raw Throwable.message)
        state.error?.let { error ->
            item(key = "detail_error", contentType = "error_banner") {
                WatchCard(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(error.messageRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        when (error.action) {
                            UiAction.Retry -> Button(
                                onClick = onRefresh,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.error_retry))
                            }

                            UiAction.SignInAgain -> Button(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.error_sign_in_again))
                            }

                            null -> Unit
                        }
                    }
                }
            }
        }

        if (state.isRefreshing && state.visibleTracks.isEmpty()) {
            item(key = "detail_loading", contentType = "loading_indicator") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        } else if (state.visibleTracks.isEmpty()) {
            item(key = "detail_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.collection_detail_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(
                items = state.visibleTracks,
                key = { it.id },
                contentType = { "track_row" },
            ) { track ->
                val isReady = track.state == TrackState.READY
                WatchRow(
                    label = track.title,
                    secondaryLabel = track.artist,
                    onClick = { if (isReady) onTrackClick(track.fullIndex) },
                    enabled = isReady,
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    leadingContent = {
                        JellyImage(
                            itemId = track.id,
                            baseUrl = state.baseUrl,
                            imageTag = track.imageTag,
                            sizeDp = 38.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    },
                    trailing = { TrackStatusIcon(state = track.state) },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }

            if (state.remainingTrackCount > 0) {
                item(key = "detail_show_more", contentType = "show_more_button") {
                    WatchRow(
                        label = pluralStringResource(
                            R.plurals.show_more_remaining,
                            state.remainingTrackCount,
                            state.remainingTrackCount,
                        ),
                        style = WatchRowStyle.Outlined,
                        onClick = onShowMore,
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                    )
                }
            }
        }
    }

    ConsentDialog(
        prompt = state.consentPrompt,
        onConfirm = onConfirmConsent,
        onDismiss = onDismissConsent,
    )
}
