package com.example.jellywrist.ui.screens.random

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.jellywrist.data.repo.LibraryRepository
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

/**
 * Dedicated Random Mix configurator (`50 / 100 / 150 / 200` max, consent-before-mutation).
 */
@Composable
fun RandomMixScreen(
    state: RandomMixUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onSelectCount: (Int) -> Unit,
    onSyncMix: () -> Unit,
    onConfirmConsent: () -> Unit,
    onDismissConsent: () -> Unit,
    onPlayMix: () -> Unit,
    onRemoveMix: () -> Unit,
    onViewAllTracks: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "random_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Summary card
        item(key = "random_summary", contentType = "summary_card") {
            WatchCard(
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.random_mix_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (state.hasActiveMix) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.collection_detail_size,
                                state.activeTrackCount,
                                formatBytes(state.estimatedBytes),
                                state.activeTrackCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.readyCount > 0) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.random_mix_ready_count,
                                    state.readyCount,
                                    state.readyCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.random_mix_not_synced),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Preset selector: 50 / 100 / 150 / 200
        item(key = "random_presets", contentType = "preset_selector") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, transformationSpec),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.random_mix_pick_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryRepository.RANDOM_PRESETS.forEach { preset ->
                        val isSelected = state.selectedCount == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .then(
                                    if (isSelected) {
                                        Modifier.background(auroraGradient())
                                    } else {
                                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    },
                                )
                                .semantics { this.selected = isSelected }
                                .clickable(
                                    enabled = !state.isSyncingMix,
                                    role = Role.RadioButton,
                                ) { onSelectCount(preset) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = preset.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Primary CTA: Sync Mix / Reshuffle
        item(key = "random_sync_cta", contentType = "primary_cta") {
            WatchRow(
                label = stringResource(
                    if (state.hasActiveMix) R.string.random_mix_reshuffle else R.string.random_mix_sync,
                ),
                leadingContent = if (state.isSyncingMix) {
                    {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    }
                } else {
                    null
                },
                leadingIcon = if (state.isSyncingMix) null else Icons.Rounded.Shuffle,
                enabled = !state.isSyncingMix,
                style = WatchRowStyle.Primary,
                onClick = onSyncMix,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Play Mix when ready tracks exist
        if (state.readyCount > 0) {
            item(key = "random_play", contentType = "action_row") {
                WatchRow(
                    label = stringResource(R.string.random_mix_play),
                    leadingIcon = Icons.Rounded.PlayArrow,
                    style = WatchRowStyle.Tonal,
                    onClick = onPlayMix,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Remove Mix when active
        if (state.hasActiveMix) {
            item(key = "random_remove", contentType = "action_row") {
                WatchRow(
                    label = stringResource(R.string.random_mix_remove),
                    leadingIcon = Icons.Rounded.DeleteOutline,
                    style = WatchRowStyle.Outlined,
                    enabled = !state.isSyncingMix,
                    onClick = onRemoveMix,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Error / Empty server result banner
        if (state.emptyServerResult) {
            item(key = "random_empty_server", contentType = "error_banner") {
                WatchCard(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.random_mix_empty_server),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        } else {
            state.error?.let { error ->
                item(key = "random_error", contentType = "error_banner") {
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
                                    onClick = onSyncMix,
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
        }

        // Preview tracks (up to 10)
        if (state.previewTracks.isNotEmpty()) {
            items(
                items = state.previewTracks,
                key = { it.id },
                contentType = { "preview_track" },
            ) { track ->
                WatchRow(
                    label = track.title,
                    secondaryLabel = track.artist,
                    onClick = onViewAllTracks,
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    leadingContent = {
                        JellyImage(
                            itemId = track.id,
                            baseUrl = state.baseUrl,
                            imageTag = track.imageTag,
                            sizeDp = 36.dp,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    },
                    trailing = { TrackStatusIcon(state = track.state) },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }

            if (state.totalTrackCount > 0) {
                item(key = "random_view_all", contentType = "view_all_row") {
                    WatchRow(
                        label = stringResource(R.string.random_mix_view_all),
                        style = WatchRowStyle.Outlined,
                        onClick = onViewAllTracks,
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
