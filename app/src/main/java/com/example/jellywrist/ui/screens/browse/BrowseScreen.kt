package com.example.jellywrist.ui.screens.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.example.jellywrist.R
import com.example.jellywrist.ui.components.JellyImage
import com.example.jellywrist.ui.components.RoundButtonStyle
import com.example.jellywrist.ui.components.RoundIconButton
import com.example.jellywrist.ui.components.RoundList
import com.example.jellywrist.ui.components.RoundMessage
import com.example.jellywrist.ui.components.RoundMetrics
import com.example.jellywrist.ui.components.centreAt
import com.example.jellywrist.ui.components.coverScale
import com.example.jellywrist.ui.components.curveAlpha
import com.example.jellywrist.ui.components.curveCoverCentre
import com.example.jellywrist.ui.components.curveScale
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.components.onCurve
import com.example.jellywrist.ui.components.rememberRoundMetrics
import com.example.jellywrist.ui.components.rowOnCurve
import com.example.jellywrist.ui.error.UiAction
import com.example.jellywrist.ui.error.labelRes
import kotlinx.coroutines.launch

/**
 * Library (DEC-022): playlists, albums and artists as round covers resting against the left curve
 * of the screen. The row in the middle is the largest.
 */
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    onCategoryChange: (BrowseCategory) -> Unit,
    onRefresh: () -> Unit,
    onShowMore: () -> Unit,
    onCollectionClick: (collectionId: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val metrics = rememberRoundMetrics()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Another category starts at its top. Done on the tap, not when the screen appears: coming back
    // from a collection must keep the position.
    val selectCategory: (BrowseCategory) -> Unit = { category ->
        if (category != state.selectedCategory) scope.launch { listState.scrollToItem(0) }
        onCategoryChange(category)
    }

    RoundList(state = listState, metrics = metrics, topPadding = LIST_TOP) {
        item(key = "browse_categories", contentType = "categories") {
            CategoryButtons(selected = state.selectedCategory, metrics = metrics, onSelect = selectCategory)
        }

        if (state.isLoading && state.items.isEmpty()) {
            item(key = "browse_loading", contentType = "loading") {
                CircularProgressIndicator(modifier = Modifier.padding(top = 8.dp).size(36.dp))
            }
        }

        state.error?.let { error ->
            item(key = "browse_error", contentType = "message") {
                RoundMessage(
                    text = stringResource(error.messageRes),
                    metrics = metrics,
                    isError = true,
                    actionLabel = error.action?.let { stringResource(it.labelRes()) },
                    onAction = if (error.action == UiAction.SignInAgain) onOpenSettings else onRefresh,
                )
            }
        }

        if (state.items.isEmpty() && !state.isLoading && state.error == null) {
            item(key = "browse_empty", contentType = "message") {
                RoundMessage(
                    text = stringResource(R.string.library_empty),
                    metrics = metrics,
                    actionLabel = stringResource(R.string.error_retry),
                    onAction = onRefresh,
                )
            }
        }

        items(items = state.items, key = { it.id }, contentType = { "collection" }) { item ->
            CollectionRow(
                item = item,
                baseUrl = state.baseUrl,
                listState = listState,
                metrics = metrics,
                onClick = { onCollectionClick(item.id) },
            )
        }

        if (state.remainingCount > 0) {
            item(key = "browse_show_more", contentType = "message") {
                RoundMessage(
                    text = null,
                    metrics = metrics,
                    actionLabel = pluralStringResource(
                        R.plurals.show_more_remaining,
                        state.remainingCount,
                        state.remainingCount,
                    ),
                    onAction = onShowMore,
                )
            }
        }
    }
}

/** Three round buttons following the top curve, with the name of the selected one below. */
@Composable
private fun CategoryButtons(
    selected: BrowseCategory,
    metrics: RoundMetrics,
    onSelect: (BrowseCategory) -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(metrics.size(HEADER_HEIGHT))) {
        BrowseCategory.entries.forEach { category ->
            val isSelected = category == selected
            RoundIconButton(
                icon = category.icon(),
                contentDescription = stringResource(category.labelRes()),
                onClick = { onSelect(category) },
                size = metrics.touch(if (isSelected) 116 else 100),
                style = if (isSelected) RoundButtonStyle.Active else RoundButtonStyle.Tonal,
                selected = isSelected,
                role = Role.Tab,
                modifier = Modifier.align(
                    when (category) {
                        BrowseCategory.PLAYLISTS -> inHeader(88f, 186f)
                        BrowseCategory.ALBUMS -> inHeader(233f, 128f)
                        BrowseCategory.ARTISTS -> inHeader(378f, 186f)
                    },
                ),
            )
        }
        Text(
            text = stringResource(selected.labelRes()),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            // The selected button already says it.
            modifier = Modifier.align(inHeader(233f, 212f)).clearAndSetSemantics {},
        )
    }
}

/** Centre at a point of the screen, for a child of the header while the list is at its top. */
private fun inHeader(x: Float, y: Float): Alignment = centreAt(x, y - LIST_TOP, height = HEADER_HEIGHT.toFloat())

@Composable
private fun CollectionRow(
    item: CollectionItemUi,
    baseUrl: String,
    listState: LazyListState,
    metrics: RoundMetrics,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.touch(ROW_HEIGHT))
            .onCurve(listState, item.id, metrics)
            // No ripple: its rectangle would show the square behind the round row.
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .requiredSize(metrics.size(COVER))
                .graphicsLayer {
                    val screen = metrics.diameter.toPx()
                    val (distance, _, squeeze) = listState.rowOnCurve(item.id, screen)
                    val scale = coverScale(distance, screen)
                    scaleX = scale
                    scaleY = scale / squeeze
                    translationX = curveCoverCentre(
                        distance = distance,
                        screenDiameter = screen,
                        coverSize = size.width * scale,
                        margin = metrics.size(EDGE_MARGIN).toPx(),
                    ) - size.width / 2f
                },
        ) {
            if (item.isLocalRandomMix) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(metrics.size(64)),
                    )
                }
            } else {
                JellyImage(
                    itemId = item.id,
                    baseUrl = baseUrl,
                    imageTag = item.imageTag,
                    sizeDp = metrics.size(COVER),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
            if (item.pinned) KeptBadge(metrics, Modifier.align(Alignment.BottomEnd))
        }

        Column(
            modifier = Modifier
                .width(metrics.size(TEXT_WIDTH))
                .graphicsLayer {
                    val screen = metrics.diameter.toPx()
                    val (distance, _, squeeze) = listState.rowOnCurve(item.id, screen)
                    val coverSize = metrics.size(COVER).toPx() * coverScale(distance, screen)
                    val scale = curveScale(distance, screen, TEXT_SHRINK)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = scale
                    scaleY = scale / squeeze
                    alpha = curveAlpha(distance, screen)
                    translationX = coverSize / 2f + metrics.size(TEXT_GAP).toPx() + curveCoverCentre(
                        distance = distance,
                        screenDiameter = screen,
                        coverSize = coverSize,
                        margin = metrics.size(EDGE_MARGIN).toPx(),
                    )
                },
        ) {
            Text(
                text = if (item.isLocalRandomMix) stringResource(R.string.random_mix_title) else item.name,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.subtitle()?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Accent dot with a check: this collection is kept on the watch. */
@Composable
private fun KeptBadge(metrics: RoundMetrics, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(metrics.size(46))
            .border(metrics.size(5), Color.Black, CircleShape)
            .padding(metrics.size(4))
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = stringResource(R.string.hub_on_your_watch),
            tint = Color.Black,
            modifier = Modifier.size(metrics.size(28)),
        )
    }
}

/** Track count, or what is still missing for a collection that is not fully on the watch yet. */
@Composable
private fun CollectionItemUi.subtitle(): String? {
    val pending = status?.takeUnless { it is CollectionSyncStatus.Ready && it.ready == it.total }
    if (pending != null) return pending.toLocalizedText()
    // The server does not always give a count: 0 means unknown until the collection is opened.
    return when {
        trackCount > 0 -> pluralStringResource(R.plurals.library_track_count, trackCount, trackCount)
        estimatedBytes > 0L -> formatBytes(estimatedBytes)
        else -> null
    }
}

private fun BrowseCategory.labelRes(): Int = when (this) {
    BrowseCategory.PLAYLISTS -> R.string.library_tab_playlists
    BrowseCategory.ALBUMS -> R.string.library_tab_albums
    BrowseCategory.ARTISTS -> R.string.library_tab_artists
}

private fun BrowseCategory.icon(): ImageVector = when (this) {
    BrowseCategory.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    BrowseCategory.ALBUMS -> Icons.Rounded.Album
    BrowseCategory.ARTISTS -> Icons.Rounded.Person
}

// Pixels of the 466 px drawings (DEC-022).
private const val LIST_TOP = 62
private const val HEADER_HEIGHT = 175
private const val ROW_HEIGHT = 122
private const val COVER = 140
private const val EDGE_MARGIN = 14
private const val TEXT_GAP = 20
private const val TEXT_WIDTH = 271
private const val TEXT_SHRINK = 0.00218f
