package com.example.jellywrist.ui.screens.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.sync.SyncState
import com.example.jellywrist.ui.components.ConsentDialog
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.StorageSummaryBar
import com.example.jellywrist.ui.components.TrackStatusIcon
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.screens.hub.HubSyncStatus

/**
 * Sync & Downloads status screen:
 * - `NowPlayingPill` when playback queue is active
 * - Top `StorageSummaryBar` card (zero `StorageGauge` / `TimeText` collision)
 * - Dedicated sync status row + stable `"Sync now"` primary CTA
 * - Bounded queue sections (`MAX_SYNC_PREVIEW = 15` active + `+X more`, up to 5 waiting/error)
 * - Zero `"Ready (700)"` list and zero per-track delete button
 */
@Composable
fun SyncScreen(
    state: SyncUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onSyncNow: () -> Unit,
    onConfirmConsent: () -> Unit,
    onDismissConsent: () -> Unit,
    onOpenStorageSettings: () -> Unit,
    onOpenSyncLog: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "sync_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Top Storage Bar Card
        item(key = "sync_storage_bar", contentType = "storage_summary") {
            WatchCard(
                onClick = onOpenStorageSettings,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                StorageSummaryBar(
                    usedBytes = state.usedBytes,
                    quotaBytes = state.quotaBytes,
                    availableDiskBytes = state.availableDiskBytes,
                )
            }
        }

        // Dedicated Sync Status row (separate from CTA label)
        item(key = "sync_status_row", contentType = "status_row") {
            SyncStatusRow(
                status = state.syncStatus,
                modifier = Modifier.transformedHeight(this, transformationSpec),
            )
        }

        // Primary CTA: label always stays "Sync now"
        item(key = "sync_cta", contentType = "primary_cta") {
            val enabled = state.syncState != SyncState.SYNCING
            WatchRow(
                label = stringResource(R.string.downloads_sync_button),
                leadingIcon = Icons.Rounded.Sync,
                style = WatchRowStyle.Primary,
                enabled = enabled,
                onClick = onSyncNow,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Downloading / Queued (up to 15 + "+X more queued")
        if (state.activeTotalCount > 0) {
            item(key = "sync_header_active", contentType = "section_header") {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.sync_section_downloading, state.activeTotalCount),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            items(
                items = state.activeTracks,
                key = { it.id },
                contentType = { "active_track" },
            ) { track ->
                // Read through a State: the indicator keeps its first lambda, and a plain value
                // captured there would never change.
                val progress by rememberUpdatedState(
                    if (track.percent >= 0f) (track.percent / 100f).coerceIn(0f, 1f) else 0f,
                )
                val progressLabel = if (track.percent >= 0f) {
                    "${track.percent.toInt()}%"
                } else {
                    formatBytes(track.downloadedBytes)
                }
                WatchRow(
                    label = track.title,
                    secondaryLabel = track.subtitle,
                    onClick = {},
                    enabled = false,
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = progressLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            if (state.overflowActiveCount > 0) {
                item(key = "sync_active_overflow", contentType = "overflow_notice") {
                    Text(
                        text = pluralStringResource(
                            R.plurals.sync_more_queued,
                            state.overflowActiveCount,
                            state.overflowActiveCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        // Waiting for Space (count + Adjust storage quota + up to 5 samples)
        if (state.waitingSpaceTotalCount > 0) {
            item(key = "sync_header_space", contentType = "section_header") {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.sync_section_waiting_space, state.waitingSpaceTotalCount),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            item(key = "sync_adjust_quota", contentType = "action_row") {
                WatchRow(
                    label = stringResource(R.string.sync_adjust_quota),
                    leadingIcon = Icons.Rounded.Storage,
                    style = WatchRowStyle.Tonal,
                    onClick = onOpenStorageSettings,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            items(
                items = state.waitingSpaceTracks,
                key = { "wait_${it.id}" },
                contentType = { "waiting_track" },
            ) { track ->
                WatchRow(
                    label = track.title,
                    secondaryLabel = track.subtitle,
                    onClick = {},
                    enabled = false,
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    trailing = { TrackStatusIcon(state = track.state) },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Errors (count + View sync log + up to 5 samples)
        if (state.errorTotalCount > 0) {
            item(key = "sync_header_errors", contentType = "section_header") {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.sync_section_errors, state.errorTotalCount),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            item(key = "sync_view_log", contentType = "action_row") {
                WatchRow(
                    label = stringResource(R.string.sync_view_log),
                    leadingIcon = Icons.Rounded.History,
                    style = WatchRowStyle.Tonal,
                    onClick = onOpenSyncLog,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
            items(
                items = state.errorTracks,
                key = { "err_${it.id}" },
                contentType = { "error_track" },
            ) { track ->
                WatchRow(
                    label = track.title,
                    secondaryLabel = track.subtitle,
                    onClick = {},
                    enabled = false,
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    trailing = { TrackStatusIcon(state = track.state) },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Empty state
        if (state.activeTotalCount == 0 &&
            state.waitingSpaceTotalCount == 0 &&
            state.errorTotalCount == 0 &&
            state.syncState != SyncState.SYNCING
        ) {
            item(key = "sync_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(R.string.downloads_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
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

@Composable
private fun SyncStatusRow(
    status: HubSyncStatus,
    modifier: Modifier = Modifier,
) {
    val (icon, textRes, tint) = when (status) {
        HubSyncStatus.SYNCED -> Triple(Icons.Rounded.CheckCircle, R.string.status_synced, MaterialTheme.colorScheme.tertiary)
        HubSyncStatus.SYNCING -> Triple(Icons.Rounded.Sync, R.string.downloads_syncing, MaterialTheme.colorScheme.primary)
        HubSyncStatus.QUEUED -> Triple(Icons.Rounded.HourglassEmpty, R.string.downloads_queued, MaterialTheme.colorScheme.primary)
        HubSyncStatus.PAUSED -> Triple(Icons.Rounded.CloudOff, R.string.downloads_paused, MaterialTheme.colorScheme.onSurfaceVariant)
        HubSyncStatus.FAILED -> Triple(Icons.Rounded.ErrorOutline, R.string.status_sync_failed, MaterialTheme.colorScheme.error)
        HubSyncStatus.WAITING_WIFI -> Triple(Icons.Rounded.WifiOff, R.string.status_waiting_wifi, MaterialTheme.colorScheme.onSurfaceVariant)
        HubSyncStatus.WAITING_CHARGER -> Triple(Icons.Rounded.BatteryAlert, R.string.status_waiting_charger, MaterialTheme.colorScheme.onSurfaceVariant)
        HubSyncStatus.WAITING_SPACE -> Triple(Icons.Rounded.Storage, R.string.status_waiting_space, MaterialTheme.colorScheme.error)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
