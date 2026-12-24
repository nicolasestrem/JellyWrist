package com.example.jellywrist.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.curvedText
import com.example.jellywrist.R
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.jellyfin.JellyfinUrls
import com.example.jellywrist.ui.components.ConsentDialog
import com.example.jellywrist.ui.components.CoverBackdrop
import com.example.jellywrist.ui.components.RoundButtonStyle
import com.example.jellywrist.ui.components.RoundIconButton
import com.example.jellywrist.ui.components.RoundList
import com.example.jellywrist.ui.components.RoundMessage
import com.example.jellywrist.ui.components.RoundMetrics
import com.example.jellywrist.ui.components.RoundTitle
import com.example.jellywrist.ui.components.TrackStatusIcon
import com.example.jellywrist.ui.components.centreAt
import com.example.jellywrist.ui.components.curveAlpha
import com.example.jellywrist.ui.components.curveScale
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.components.formatDuration
import com.example.jellywrist.ui.components.onArc
import com.example.jellywrist.ui.components.onCurve
import com.example.jellywrist.ui.components.rememberRoundMetrics
import com.example.jellywrist.ui.components.rowOnCurve
import com.example.jellywrist.ui.error.UiAction
import com.example.jellywrist.ui.error.labelRes
import kotlin.math.abs

/**
 * Album, playlist, artist or random mix (DEC-022): the first page is the cover with the main
 * actions, the songs follow below it, largest in the middle of the screen.
 */
@Composable
fun CollectionDetailScreen(
    state: CollectionDetailUiState,
    currentTrackId: String?,
    onTogglePinned: () -> Unit,
    onConfirmConsent: () -> Unit,
    onDismissConsent: () -> Unit,
    onRefresh: () -> Unit,
    onShowMore: () -> Unit,
    onPlayCollection: () -> Unit,
    onShuffleCollection: () -> Unit,
    onTrackClick: (index: Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val metrics = rememberRoundMetrics()
    val listState = rememberLazyListState()
    var confirmRemoval by remember { mutableStateOf(false) }

    RoundList(state = listState, metrics = metrics, topPadding = 0, transparentClock = true) {
        item(key = "detail_cover", contentType = "cover") {
            Box(Modifier.size(metrics.diameter)) {
                CoverPage(
                    state = state,
                    metrics = metrics,
                    onKeep = onTogglePinned,
                    onRemove = { confirmRemoval = true },
                    onPlay = onPlayCollection,
                    onShuffle = onShuffleCollection,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings,
                )
            }
        }

        val error = state.error
        // Without any song the cover page itself shows the error and its action.
        if (error != null && state.totalTrackCount > 0) {
            item(key = "detail_error", contentType = "message") {
                RoundMessage(
                    text = stringResource(error.messageRes),
                    metrics = metrics,
                    isError = true,
                    actionLabel = error.action?.let { stringResource(it.labelRes()) },
                    onAction = if (error.action == UiAction.SignInAgain) onOpenSettings else onRefresh,
                )
            }
        }

        if (state.unsupportedCount > 0) {
            item(key = "detail_unsupported_notice", contentType = "message") {
                RoundMessage(
                    text = pluralStringResource(
                        R.plurals.collection_detail_unsupported_notice,
                        state.unsupportedCount,
                        state.unsupportedCount,
                    ),
                    metrics = metrics,
                )
            }
        }

        items(items = state.visibleTracks, key = { it.id }, contentType = { "track" }) { track ->
            TrackRow(
                track = track,
                showArtist = state.showTrackArtists,
                isCurrent = track.id == currentTrackId,
                listState = listState,
                metrics = metrics,
                onClick = { onTrackClick(track.fullIndex) },
            )
        }

        if (state.remainingTrackCount > 0) {
            item(key = "detail_show_more", contentType = "message") {
                RoundMessage(
                    text = null,
                    metrics = metrics,
                    actionLabel = pluralStringResource(
                        R.plurals.show_more_remaining,
                        state.remainingTrackCount,
                        state.remainingTrackCount,
                    ),
                    onAction = onShowMore,
                )
            }
        }
    }

    ConsentDialog(
        prompt = state.consentPrompt,
        onConfirm = onConfirmConsent,
        onDismiss = onDismissConsent,
    )
    RemoveDialog(
        visible = confirmRemoval,
        onConfirm = {
            confirmRemoval = false
            onTogglePinned()
        },
        onDismiss = { confirmRemoval = false },
    )
}

@Composable
private fun BoxScope.CoverPage(
    state: CollectionDetailUiState,
    metrics: RoundMetrics,
    onKeep: () -> Unit,
    onRemove: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val coverId = state.heroTrackId
    val coverTag = state.heroImageTag
    CoverBackdrop(
        url = remember(state.baseUrl, coverId, coverTag) {
            if (coverId != null && coverTag != null && state.baseUrl.isNotBlank()) {
                JellyfinUrls.primaryImage(
                    baseUrl = state.baseUrl,
                    itemId = coverId,
                    tag = coverTag,
                    fillWidth = JellyfinUrls.FULL_SCREEN_COVER_WIDTH,
                )
            } else {
                null
            }
        },
    )
    RoundTitle(
        title = if (state.isLocalRandomMix) stringResource(R.string.random_mix_title) else state.collectionName,
        subtitle = state.coverSubtitle(),
        top = 74,
        metrics = metrics,
        subtitleMaxLines = 2,
        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
    )

    MainAction(
        state = state,
        metrics = metrics,
        onKeep = onKeep,
        onPlay = onPlay,
        onRefresh = onRefresh,
        onOpenSettings = onOpenSettings,
        modifier = Modifier.align(centreAt(233f, 258f)),
    )
    if (state.readyCount > 0) {
        RoundIconButton(
            icon = Icons.Rounded.Shuffle,
            contentDescription = stringResource(R.string.player_shuffle),
            onClick = onShuffle,
            size = metrics.touch(SIDE_BUTTON),
            modifier = Modifier.align(onArc(SIDE_RADIUS, -SIDE_ANGLE)),
        )
    }
    // Before anything is on the watch, keeping it is the main action instead.
    if (state.pinned || state.readyCount > 0) {
        RoundIconButton(
            icon = if (state.pinned) Icons.Rounded.Check else Icons.Rounded.Download,
            contentDescription = stringResource(
                if (state.pinned) R.string.collection_detail_remove else R.string.collection_detail_keep,
            ),
            onClick = if (state.pinned) onRemove else onKeep,
            size = metrics.touch(SIDE_BUTTON),
            style = if (state.pinned) RoundButtonStyle.Active else RoundButtonStyle.OnCover,
            modifier = Modifier.align(onArc(SIDE_RADIUS, SIDE_ANGLE)),
        )
    }

    if (state.estimatedBytes > 0L) {
        val size = formatBytes(state.estimatedBytes)
        CurvedLayout(
            modifier = Modifier.fillMaxSize().padding(6.dp),
            anchor = 90f,
            angularDirection = CurvedDirection.Angular.Reversed,
        ) {
            curvedText(text = size, color = Color.White, fontSize = 14.sp)
        }
    }
}

/** The large button: play, or what has to happen before the collection can play. */
@Composable
private fun MainAction(
    state: CollectionDetailUiState,
    metrics: RoundMetrics,
    onKeep: () -> Unit,
    onPlay: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = metrics.touch(148)

    @Composable
    fun Action(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
        RoundIconButton(
            icon = icon,
            contentDescription = description,
            onClick = onClick,
            size = size,
            style = RoundButtonStyle.Main,
            enabled = enabled,
            modifier = modifier,
        )
    }

    val error = state.error
    when {
        state.readyCount > 0 ->
            Action(Icons.Rounded.PlayArrow, stringResource(R.string.collection_detail_play), onClick = onPlay)

        state.totalTrackCount == 0 && state.isRefreshing ->
            CircularProgressIndicator(modifier = modifier.size(size))

        state.totalTrackCount == 0 && error?.action == UiAction.SignInAgain ->
            Action(Icons.Rounded.Tune, stringResource(R.string.error_sign_in_again), onClick = onOpenSettings)

        state.totalTrackCount == 0 ->
            Action(Icons.Rounded.Refresh, stringResource(R.string.error_retry), onClick = onRefresh)

        state.pinned -> Action(
            icon = Icons.Rounded.Downloading,
            description = stringResource(R.string.track_status_downloading),
            enabled = false,
            onClick = {},
        )

        else -> Action(Icons.Rounded.Download, stringResource(R.string.collection_detail_keep), onClick = onKeep)
    }
}

@Composable
private fun TrackRow(
    track: TrackRowUi,
    showArtist: Boolean,
    isCurrent: Boolean,
    listState: LazyListState,
    metrics: RoundMetrics,
    onClick: () -> Unit,
) {
    val isReady = track.state == TrackState.READY
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = metrics.touch(TRACK_HEIGHT))
            .onCurve(listState, track.id, metrics)
            // No ripple: its rectangle would show the square behind the round list.
            .clickable(interactionSource = null, indication = null, enabled = isReady, onClick = onClick)
            .graphicsLayer {
                val screen = metrics.diameter.toPx()
                val (distance, _, squeeze) = listState.rowOnCurve(track.id, screen)
                val scale = curveScale(distance, screen, TRACK_SHRINK)
                scaleX = scale
                scaleY = scale / squeeze
                alpha = curveAlpha(distance, screen) * if (isReady) 1f else 0.6f
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleLarge,
            fontSize = 22.sp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(metrics.size(TRACK_WIDTH)),
        )
        Row(
            modifier = Modifier
                .widthIn(max = metrics.size(TRACK_WIDTH))
                .graphicsLayer {
                    // Only the song in the middle shows its details.
                    val distance = listState.rowOnCurve(track.id, metrics.diameter.toPx()).distance
                    val reach = size.height.coerceAtLeast(1f) * DETAILS_REACH
                    alpha = (1f - abs(distance) / reach).coerceIn(0f, 1f)
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isReady) TrackStatusIcon(state = track.state, size = 16.dp)
            Text(
                text = listOfNotNull(
                    track.artist?.takeIf { showArtist && it.isNotBlank() },
                    track.durationMs.takeIf { it > 0L }?.let(::formatDuration),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RemoveDialog(visible: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onConfirm) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
        title = {
            Text(
                text = stringResource(R.string.collection_detail_remove_confirm_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.collection_detail_remove_confirm_body),
                textAlign = TextAlign.Center,
            )
        },
    )
}

/** The line under the title: what is wrong, what is missing, or how many songs there are. */
@Composable
private fun CollectionDetailUiState.coverSubtitle(): String? = when {
    totalTrackCount == 0 && error != null -> stringResource(error.messageRes)
    totalTrackCount == 0 && isRefreshing -> null
    totalTrackCount == 0 -> stringResource(R.string.collection_detail_empty)
    pinned && readyCount < totalTrackCount ->
        pluralStringResource(R.plurals.status_ready_fraction, readyCount, readyCount, totalTrackCount)

    else -> pluralStringResource(R.plurals.library_track_count, totalTrackCount, totalTrackCount)
}

// Pixels of the 466 px drawings (DEC-022).
private const val SIDE_BUTTON = 96
private const val SIDE_RADIUS = 166f
private const val SIDE_ANGLE = 66f
private const val TRACK_HEIGHT = 98
private const val TRACK_WIDTH = 400
private const val TRACK_SHRINK = 0.0043f

/** Distance from the middle at which a song's details are gone, in heights of that line. */
private const val DETAILS_REACH = 2.2f
