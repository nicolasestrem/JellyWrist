package com.example.jellywrist.ui.screens.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.AuroraButton
import com.example.jellywrist.ui.components.JellyImage
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.theme.auroraGradient

/**
 * Watch Launcher Hub (`hub`):
 * 1. Live Player Hero Card (1-tap to Player, 1-tap Play/Pause)
 * 2. Pinned Collections ("On Your Watch") or Get Started card
 * 3. Quick Actions (Browse Library, Random Mix)
 * 4. Sync & Storage Summary Card
 * 5. Settings
 */
@Composable
fun HubScreen(
    state: HubUiState,
    playerSnapshot: PlayerUiSnapshot,
    onTogglePlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    onCollectionClick: (collectionId: String) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenRandomMix: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()

    WatchScreenColumn {
        // 1. Live Player Hero Card
        item(key = "hub_player_hero", contentType = "player_hero") {
            val transformation = SurfaceTransformation(transformationSpec)
            val mod = Modifier.transformedHeight(this, transformationSpec)
            if (playerSnapshot.hasQueue) {
                WatchCard(
                    onClick = onOpenPlayer,
                    modifier = mod,
                    transformation = transformation,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playerSnapshot.title?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.player_unknown_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            playerSnapshot.artist?.takeIf { it.isNotBlank() }?.let { artist ->
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        AuroraButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = if (playerSnapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (playerSnapshot.isPlaying) R.string.player_pause else R.string.player_play,
                                ),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            } else {
                WatchRow(
                    label = stringResource(R.string.hub_player_title),
                    secondaryLabel = stringResource(R.string.hub_player_subtitle),
                    leadingIcon = Icons.Rounded.MusicNote,
                    onClick = onOpenPlayer,
                    style = WatchRowStyle.Tonal,
                    modifier = mod,
                    transformation = transformation,
                )
            }
        }

        // 2. Pinned Collections ("On Your Watch") OR Get Started Card
        if (state.pinnedCollections.isNotEmpty()) {
            item(key = "hub_pinned_header", contentType = "section_header") {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.hub_on_your_watch),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            items(
                items = state.pinnedCollections,
                key = { it.id },
                contentType = { "pinned_collection" },
            ) { item ->
                val displayName = if (item.isLocalRandomMix) {
                    stringResource(R.string.random_mix_title)
                } else {
                    item.name
                }
                WatchRow(
                    label = displayName,
                    secondaryLabel = item.status.toLocalizedText(),
                    onClick = { onCollectionClick(item.id) },
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    leadingContent = {
                        if (item.isLocalRandomMix) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(auroraGradient()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            JellyImage(
                                itemId = item.id,
                                baseUrl = state.baseUrl,
                                imageTag = item.imageTag,
                                sizeDp = 38.dp,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        }
                    },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        } else if (state.isLoaded) {
            item(key = "hub_get_started", contentType = "get_started_card") {
                WatchCard(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.hub_get_started_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.hub_get_started_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = onOpenBrowse,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hub_browse_playlists),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = onOpenRandomMix,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hub_random_mix),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 3. Quick Actions
        item(key = "hub_action_browse", contentType = "action_row") {
            WatchRow(
                label = stringResource(R.string.hub_browse_library),
                leadingIcon = Icons.Rounded.LibraryMusic,
                onClick = onOpenBrowse,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }
        item(key = "hub_action_random_mix", contentType = "action_row") {
            val mixCount = state.randomMixActiveCount
            val mixSubtitle = when {
                !state.isLoaded -> null
                mixCount != null -> pluralStringResource(R.plurals.random_mix_tracks_badge, mixCount, mixCount)
                else -> stringResource(R.string.random_mix_off)
            }
            WatchRow(
                label = stringResource(R.string.hub_random_mix),
                secondaryLabel = mixSubtitle,
                leadingIcon = Icons.Rounded.Shuffle,
                onClick = onOpenRandomMix,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // 4. Sync & Storage Summary Card
        item(key = "hub_storage_sync", contentType = "storage_card") {
            val fraction = if (state.quotaBytes <= 0L) {
                0f
            } else {
                (state.usedBytes.toFloat() / state.quotaBytes).coerceIn(0f, 1f)
            }
            val overQuota = state.quotaBytes > 0L && state.usedBytes > state.quotaBytes
            val indicatorBrush = if (overQuota) {
                SolidColor(MaterialTheme.colorScheme.error)
            } else {
                auroraGradient()
            }
            val trackBrush = SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh)

            WatchCard(
                onClick = onOpenSync,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.hub_storage_sync),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        // Blank until loaded: the line keeps its height and no wrong figure shows.
                        text = if (state.isLoaded) {
                            "${formatBytes(state.usedBytes)} / ${formatBytes(state.quotaBytes)}"
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (overQuota) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ProgressIndicatorDefaults.colors(
                            indicatorBrush = indicatorBrush,
                            trackBrush = trackBrush,
                            overflowTrackBrush = trackBrush,
                            disabledIndicatorBrush = trackBrush,
                            disabledTrackBrush = trackBrush,
                            disabledOverflowTrackBrush = trackBrush,
                        ),
                    )
                    Text(
                        text = if (state.isLoaded) state.syncStatus.toLocalizedText() else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.syncStatus == HubSyncStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 5. Settings
        item(key = "hub_settings", contentType = "settings_button") {
            WatchRow(
                label = stringResource(R.string.library_nav_settings),
                leadingIcon = Icons.Rounded.Settings,
                style = WatchRowStyle.Outlined,
                onClick = onOpenSettings,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }
    }
}

@Composable
internal fun CollectionSyncStatus.toLocalizedText(): String = when (this) {
    is CollectionSyncStatus.Ready -> pluralStringResource(R.plurals.status_ready_fraction, ready, ready, total)
    is CollectionSyncStatus.Downloading -> stringResource(R.string.status_downloading_fraction, done, total)
    CollectionSyncStatus.WaitingForWifi -> stringResource(R.string.status_waiting_wifi)
    CollectionSyncStatus.WaitingForCharger -> stringResource(R.string.status_waiting_charger)
    CollectionSyncStatus.WaitingForSpace -> stringResource(R.string.status_waiting_space)
    is CollectionSyncStatus.Errors -> pluralStringResource(R.plurals.status_errors_count, count, count)
    is CollectionSyncStatus.Queued -> pluralStringResource(R.plurals.status_ready_fraction, done, done, total)
}

@Composable
private fun HubSyncStatus.toLocalizedText(): String = when (this) {
    HubSyncStatus.SYNCED -> stringResource(R.string.status_synced)
    HubSyncStatus.SYNCING -> stringResource(R.string.downloads_syncing)
    HubSyncStatus.QUEUED -> stringResource(R.string.downloads_queued)
    HubSyncStatus.PAUSED -> stringResource(R.string.downloads_paused)
    HubSyncStatus.FAILED -> stringResource(R.string.status_sync_failed)
    HubSyncStatus.WAITING_WIFI -> stringResource(R.string.status_waiting_wifi)
    HubSyncStatus.WAITING_CHARGER -> stringResource(R.string.status_waiting_charger)
    HubSyncStatus.WAITING_SPACE -> stringResource(R.string.status_waiting_space)
}
