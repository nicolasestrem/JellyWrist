package com.example.jellywrist.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.AuroraButton
import com.example.jellywrist.ui.components.AuroraSeekBar
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatDuration
import com.example.jellywrist.ui.theme.auroraScrimCenter

/**
 * Full-screen Aurora audio player + crown volume (DEC-017, GAP-021).
 *
 * Uses [WatchScreenColumn] (`ScreenScaffold` + `TransformingLazyColumn`) with
 * `rotaryScrollEnabled = false` so `TimeText` and bezel clearances follow the standard
 * Watch Launcher Hub scrollable discipline while rotary crown events always adjust
 * system media volume (both during active playback and on the empty state).
 *
 * [positionMs] is a lambda so the one-second tick only recomposes the seek bar item.
 */
@Composable
fun PlayerScreen(
    snapshot: PlayerUiSnapshot,
    positionMs: () -> Long,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onRotaryDelta: (Float) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenRandomMix: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val playPauseDescription = stringResource(
        if (snapshot.isPlaying) R.string.player_pause else R.string.player_play,
    )
    val repeatDescription = stringResource(
        if (snapshot.repeatMode == Player.REPEAT_MODE_ONE) {
            R.string.player_repeat_one
        } else {
            R.string.player_repeat
        },
    )
    val context = LocalContext.current
    val artworkRequest = remember(context, snapshot.artworkUri) {
        snapshot.artworkUri?.let { uri ->
            ImageRequest.Builder(context)
                .data(uri)
                .crossfade(true)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { event ->
                onRotaryDelta(event.verticalScrollPixels)
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        if (artworkRequest != null) {
            AsyncImage(
                model = artworkRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(BACKGROUND_ARTWORK_ALPHA),
            )
        }
        Box(modifier = Modifier.fillMaxSize().background(auroraScrimCenter()))

        WatchScreenColumn(
            horizontalPadding = 14.dp,
            verticalSpacing = 8.dp,
            rotaryScrollEnabled = false,
        ) {
            if (!snapshot.hasQueue) {
                item(key = "empty_header", contentType = "header") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = stringResource(R.string.player_empty),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = "empty_browse", contentType = "action") {
                    WatchRow(
                        label = stringResource(R.string.player_open_browse),
                        leadingIcon = Icons.Rounded.LibraryMusic,
                        style = WatchRowStyle.Primary,
                        onClick = onOpenBrowse,
                    )
                }
                item(key = "empty_random", contentType = "action") {
                    WatchRow(
                        label = stringResource(R.string.player_open_random_mix),
                        leadingIcon = Icons.Rounded.Shuffle,
                        style = WatchRowStyle.Tonal,
                        onClick = onOpenRandomMix,
                    )
                }
            } else {
                item(key = "track_header", contentType = "header") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = snapshot.title ?: stringResource(R.string.player_unknown_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (!snapshot.artist.isNullOrBlank()) {
                            Text(
                                text = snapshot.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                item(key = "seek_bar", contentType = "seek") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AuroraSeekBar(
                            positionMs = positionMs(),
                            durationMs = snapshot.durationMs,
                            onSeek = onSeekTo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatDuration(positionMs()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatDuration(snapshot.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "transports", contentType = "controls") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onPrevious,
                                modifier = Modifier.size(48.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.player_previous),
                                    modifier = Modifier.size(24.dp),
                                )
                            }

                            AuroraButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(
                                    imageVector = if (snapshot.isPlaying) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = playPauseDescription,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }

                            Button(
                                onClick = onNext,
                                modifier = Modifier.size(48.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.player_next),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        ) {
                            Button(
                                onClick = onToggleShuffle,
                                modifier = Modifier.size(40.dp),
                                colors = if (snapshot.shuffle) {
                                    ButtonDefaults.buttonColors()
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = stringResource(R.string.player_shuffle),
                                    modifier = Modifier.size(24.dp),
                                )
                            }

                            Button(
                                onClick = onCycleRepeat,
                                modifier = Modifier.size(40.dp),
                                colors = if (snapshot.repeatMode != Player.REPEAT_MODE_OFF) {
                                    ButtonDefaults.buttonColors()
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                            ) {
                                Icon(
                                    imageVector = if (snapshot.repeatMode == Player.REPEAT_MODE_ONE) {
                                        Icons.Rounded.RepeatOne
                                    } else {
                                        Icons.Rounded.Repeat
                                    },
                                    contentDescription = repeatDescription,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val BACKGROUND_ARTWORK_ALPHA = 0.35f
