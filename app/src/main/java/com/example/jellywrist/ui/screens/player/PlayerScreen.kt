package com.example.jellywrist.ui.screens.player

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.ClockOnCover
import com.example.jellywrist.ui.components.CoverBackdrop
import com.example.jellywrist.ui.components.ProgressRing
import com.example.jellywrist.ui.components.RoundButtonStyle
import com.example.jellywrist.ui.components.RoundIconButton
import com.example.jellywrist.ui.components.RoundMetrics
import com.example.jellywrist.ui.components.RoundTitle
import com.example.jellywrist.ui.components.centreAt
import com.example.jellywrist.ui.components.formatDuration
import com.example.jellywrist.ui.components.onArc
import com.example.jellywrist.ui.components.rememberRoundMetrics
import com.example.jellywrist.ui.components.seekPositionForFraction

/**
 * Player (DEC-022): the cover fills the screen, progress runs around its edge and the crown sets
 * the volume, on the empty state too.
 *
 * [positionMs] is a lambda so the one-second tick only redraws the ring.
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
    val metrics = rememberRoundMetrics()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    var seekPreview by remember { mutableStateOf<Float?>(null) }

    ScreenScaffold(timeText = { ClockOnCover(inset = CLOCK_INSET) }) {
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
            CoverBackdrop(url = snapshot.artworkUri?.toString())

            if (!snapshot.hasQueue) {
                EmptyPlayer(metrics, onOpenBrowse, onOpenRandomMix)
                return@Box
            }

            ProgressRing(
                fraction = {
                    seekPreview ?: if (snapshot.durationMs > 0L) {
                        (positionMs().toFloat() / snapshot.durationMs).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                },
                description = stringResource(R.string.player_position),
                durationMs = snapshot.durationMs,
                onPreview = { seekPreview = it },
                onSeek = onSeekTo,
            )

            RoundTitle(
                title = snapshot.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.player_unknown_title),
                // Where the finger would land takes the place of the artist while seeking.
                subtitle = seekPreview?.let { fraction ->
                    val target = seekPositionForFraction(fraction, snapshot.durationMs)
                    "${formatDuration(target)} / ${formatDuration(snapshot.durationMs)}"
                } ?: snapshot.artist,
                top = 72,
                metrics = metrics,
            )

            PlaybackControls(
                snapshot = snapshot,
                metrics = metrics,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
            )
        }
    }
}

@Composable
private fun BoxScope.PlaybackControls(
    snapshot: PlayerUiSnapshot,
    metrics: RoundMetrics,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    RoundIconButton(
        icon = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        contentDescription = stringResource(if (snapshot.isPlaying) R.string.player_pause else R.string.player_play),
        onClick = onTogglePlayPause,
        size = metrics.touch(148),
        style = RoundButtonStyle.Main,
        modifier = Modifier.align(centreAt(233f, 240f)),
    )
    RoundIconButton(
        icon = Icons.Rounded.SkipPrevious,
        contentDescription = stringResource(R.string.player_previous),
        onClick = onPrevious,
        size = metrics.touch(104),
        modifier = Modifier.align(centreAt(75f, 240f)),
    )
    RoundIconButton(
        icon = Icons.Rounded.SkipNext,
        contentDescription = stringResource(R.string.player_next),
        onClick = onNext,
        size = metrics.touch(104),
        modifier = Modifier.align(centreAt(391f, 240f)),
    )
    RoundIconButton(
        icon = Icons.Rounded.Shuffle,
        contentDescription = stringResource(R.string.player_shuffle),
        onClick = onToggleShuffle,
        size = metrics.touch(96),
        style = if (snapshot.shuffle) RoundButtonStyle.Active else RoundButtonStyle.Bare,
        selected = snapshot.shuffle,
        modifier = Modifier.align(onArc(158f, -32f)),
    )
    val repeatOne = snapshot.repeatMode == Player.REPEAT_MODE_ONE
    val repeats = snapshot.repeatMode != Player.REPEAT_MODE_OFF
    RoundIconButton(
        icon = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
        contentDescription = stringResource(if (repeatOne) R.string.player_repeat_one else R.string.player_repeat),
        onClick = onCycleRepeat,
        size = metrics.touch(96),
        style = if (repeats) RoundButtonStyle.Active else RoundButtonStyle.Bare,
        selected = repeats,
        modifier = Modifier.align(onArc(158f, 32f)),
    )
}

@Composable
private fun BoxScope.EmptyPlayer(
    metrics: RoundMetrics,
    onOpenBrowse: () -> Unit,
    onOpenRandomMix: () -> Unit,
) {
    Column(
        modifier = Modifier.align(Alignment.Center).width(metrics.size(310)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.hub_nothing_playing),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenBrowse, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.player_open_browse),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = onOpenRandomMix,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.filledTonalButtonColors(),
        ) {
            Text(
                text = stringResource(R.string.player_open_random_mix),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private val CLOCK_INSET = 9.dp
