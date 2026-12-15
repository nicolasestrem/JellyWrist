package com.example.jellywrist.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.StorageGauge
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes

/**
 * Dedicated storage quota screen (`settings/storage`):
 * - `NowPlayingPill` when playback queue is active
 * - Centered `StorageGauge` safely below `TimeText` showing Used vs Quota
 * - Free space on watch caption
 * - `+/- 1 GB` stepper buttons
 * - Explicit warning when `usedBytes > quotaBytes`
 */
@Composable
fun SettingsStorageScreen(
    state: SettingsUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onQuotaChange: (Long) -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()
    val overQuota = state.usedBytes > state.settings.quotaBytes

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "storage_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        item(key = "storage_gauge", contentType = "storage_gauge") {
            StorageGauge(
                usedBytes = state.usedBytes,
                totalBytes = state.settings.quotaBytes,
                diameter = 128.dp,
                center = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.settings_used_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatBytes(state.usedBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (overQuota) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = stringResource(
                                R.string.downloads_storage_total,
                                formatBytes(state.settings.quotaBytes),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                },
            )
        }

        item(key = "storage_available", contentType = "available_caption") {
            Text(
                text = stringResource(
                    R.string.settings_available,
                    formatBytes(state.availableDiskBytes),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        item(key = "storage_quota_stepper", contentType = "quota_stepper") {
            val step = SettingsViewModel.QUOTA_STEP_BYTES
            val minQuota = SettingsViewModel.MIN_QUOTA_BYTES
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = { onQuotaChange((state.settings.quotaBytes - step).coerceAtLeast(minQuota)) },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = stringResource(R.string.settings_decrease_quota),
                    )
                }
                Text(
                    text = formatBytes(state.settings.quotaBytes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(
                    onClick = { onQuotaChange(state.settings.quotaBytes + step) },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.settings_increase_quota),
                    )
                }
            }
        }

        if (overQuota) {
            item(key = "storage_over_quota_warning", contentType = "warning_card") {
                WatchCard(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_over_quota_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
