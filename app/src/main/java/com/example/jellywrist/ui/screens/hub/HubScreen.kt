package com.example.jellywrist.ui.screens.hub

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.ClockOnCover
import com.example.jellywrist.ui.components.CoverBackdrop
import com.example.jellywrist.ui.components.RoundButtonStyle
import com.example.jellywrist.ui.components.RoundIconButton
import com.example.jellywrist.ui.components.RoundTitle
import com.example.jellywrist.ui.components.centreAt
import com.example.jellywrist.ui.components.onArc
import com.example.jellywrist.ui.components.rememberRoundMetrics

/**
 * Home (`hub`, DEC-022): the cover of the current track fills the screen, play/pause sits in the
 * middle, and the four destinations follow the bottom curve.
 */
@Composable
fun HubScreen(
    state: HubUiState,
    playerSnapshot: PlayerUiSnapshot,
    onTogglePlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenRandomMix: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val metrics = rememberRoundMetrics()
    val hasQueue = playerSnapshot.hasQueue

    ScreenScaffold(timeText = { ClockOnCover() }) {
        Box(Modifier.fillMaxSize()) {
            CoverBackdrop(url = playerSnapshot.artworkUri?.toString())

            if (hasQueue) {
                RoundTitle(
                    title = playerSnapshot.title?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.player_unknown_title),
                    subtitle = playerSnapshot.artist,
                    top = TITLE_TOP,
                    metrics = metrics,
                    modifier = Modifier.clickable(
                        onClickLabel = stringResource(R.string.hub_open_player),
                        onClick = onOpenPlayer,
                    ),
                )
                RoundIconButton(
                    icon = if (playerSnapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (playerSnapshot.isPlaying) R.string.player_pause else R.string.player_play,
                    ),
                    onClick = onTogglePlayPause,
                    size = metrics.touch(MAIN_BUTTON),
                    style = RoundButtonStyle.Main,
                    modifier = Modifier.align(centreAt(233f, 226f)),
                )
            } else {
                if (state.isLoaded) {
                    RoundTitle(
                        title = stringResource(
                            if (state.hasMusicOnWatch) R.string.hub_nothing_playing else R.string.hub_get_started_title,
                        ),
                        subtitle = null,
                        top = TITLE_TOP,
                        metrics = metrics,
                        titleStyle = MaterialTheme.typography.titleMedium,
                        titleMaxLines = 2,
                    )
                }
                RoundIconButton(
                    icon = Icons.Rounded.LibraryMusic,
                    contentDescription = stringResource(R.string.hub_browse_library),
                    onClick = onOpenBrowse,
                    size = metrics.touch(MAIN_BUTTON),
                    style = RoundButtonStyle.Main,
                    modifier = Modifier.align(centreAt(233f, 226f)),
                )
            }

            val smallButton = metrics.touch(SMALL_BUTTON)
            // Without a queue the main button already opens the library: the player takes its place.
            RoundIconButton(
                icon = if (hasQueue) Icons.Rounded.LibraryMusic else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(
                    if (hasQueue) R.string.hub_browse_library else R.string.hub_open_player,
                ),
                onClick = if (hasQueue) onOpenBrowse else onOpenPlayer,
                size = smallButton,
                modifier = Modifier.align(onArc(ARC_RADIUS, -76f)),
            )
            RoundIconButton(
                icon = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.random_mix_title),
                onClick = onOpenRandomMix,
                size = smallButton,
                modifier = Modifier.align(onArc(ARC_RADIUS, -26f)),
            )
            RoundIconButton(
                icon = Icons.Rounded.Sync,
                contentDescription = listOfNotNull(
                    stringResource(R.string.hub_storage_sync),
                    if (state.isLoaded) stringResource(state.syncStatus.labelRes()) else null,
                ).joinToString(),
                onClick = onOpenSync,
                size = smallButton,
                style = when (state.syncStatus) {
                    HubSyncStatus.SYNCING -> RoundButtonStyle.Active
                    HubSyncStatus.FAILED -> RoundButtonStyle.Problem
                    else -> RoundButtonStyle.OnCover
                },
                modifier = Modifier.align(onArc(ARC_RADIUS, 26f)),
            )
            RoundIconButton(
                icon = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.library_nav_settings),
                onClick = onOpenSettings,
                size = smallButton,
                modifier = Modifier.align(onArc(ARC_RADIUS, 76f)),
            )
        }
    }
}

@StringRes
private fun HubSyncStatus.labelRes(): Int = when (this) {
    HubSyncStatus.SYNCED -> R.string.status_synced
    HubSyncStatus.SYNCING -> R.string.downloads_syncing
    HubSyncStatus.QUEUED -> R.string.downloads_queued
    HubSyncStatus.PAUSED -> R.string.downloads_paused
    HubSyncStatus.FAILED -> R.string.status_sync_failed
    HubSyncStatus.WAITING_WIFI -> R.string.status_waiting_wifi
    HubSyncStatus.WAITING_CHARGER -> R.string.status_waiting_charger
    HubSyncStatus.WAITING_SPACE -> R.string.status_waiting_space
}

private const val TITLE_TOP = 58
private const val MAIN_BUTTON = 136
private const val SMALL_BUTTON = 96
private const val ARC_RADIUS = 174f
