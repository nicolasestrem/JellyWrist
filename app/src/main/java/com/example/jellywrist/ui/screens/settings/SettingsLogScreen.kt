package com.example.jellywrist.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchScreenColumn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sync log screen (`settings/log`):
 * - `NowPlayingPill` when playback queue is active
 * - Last 10 sync entries with `remember`ed `SimpleDateFormat` and full readable status
 */
@Composable
fun SettingsLogScreen(
    state: SettingsUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()
    val dateFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "log_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        if (state.syncLog.isEmpty()) {
            item(key = "log_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_log_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            items(
                items = state.syncLog.take(SettingsViewModel.MAX_LOG_ENTRIES),
                key = { it.id },
                contentType = { "sync_log_entry" },
            ) { entry ->
                val time = dateFormat.format(Date(entry.startedAtEpochMs))
                val (outcomeIcon, outcomeLabelRes, outcomeTint) = when (entry.outcome) {
                    SyncOutcome.SUCCESS -> Triple(
                        Icons.Rounded.Check,
                        R.string.settings_log_outcome_success,
                        MaterialTheme.colorScheme.tertiary,
                    )
                    SyncOutcome.PARTIAL -> Triple(
                        Icons.Rounded.Sync,
                        R.string.settings_log_outcome_partial,
                        MaterialTheme.colorScheme.primary,
                    )
                    SyncOutcome.PAUSED -> Triple(
                        Icons.Rounded.CloudOff,
                        R.string.downloads_paused,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SyncOutcome.FAILED -> Triple(
                        Icons.Rounded.ErrorOutline,
                        R.string.settings_log_outcome_failed,
                        MaterialTheme.colorScheme.error,
                    )
                }

                WatchCard(
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = outcomeIcon,
                            contentDescription = null,
                            tint = outcomeTint,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "$time · ${stringResource(outcomeLabelRes)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val stats = buildString {
                                append("+${entry.added}  −${entry.removed}")
                                if (entry.deferredForBudget > 0) {
                                    append(" · ")
                                    append(
                                        pluralStringResource(
                                            R.plurals.settings_log_deferred,
                                            entry.deferredForBudget,
                                            entry.deferredForBudget,
                                        ),
                                    )
                                }
                            }
                            Text(
                                text = stats,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            entry.message?.takeIf { it.isNotBlank() }?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
