package com.example.jellywrist.ui.screens.browse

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.JellyImage
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes
import com.example.jellywrist.ui.error.UiAction
import com.example.jellywrist.ui.error.UiError
import com.example.jellywrist.ui.screens.hub.toLocalizedText
import com.example.jellywrist.ui.theme.auroraGradient

/**
 * Segmented catalog browser (`Playlists`, `Albums`, `Artists` — no flat Songs dump).
 */
@Composable
fun BrowseScreen(
    state: BrowseUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onCategoryChange: (BrowseCategory) -> Unit,
    onRefresh: () -> Unit,
    onShowMore: () -> Unit,
    onCollectionClick: (collectionId: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()

    WatchScreenColumn(horizontalPadding = 8.dp) {
        if (playerSnapshot.hasQueue) {
            item(key = "browse_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Compact 3-segment selector sized to fit 192dp (384px) & 466px screens cleanly in EN & FR.
        item(key = "browse_category_selector", contentType = "category_selector") {
            CategorySegmentBar(
                selected = state.selectedCategory,
                onSelect = onCategoryChange,
                modifier = Modifier.transformedHeight(this, transformationSpec),
            )
        }

        if (state.isLoading && state.items.isEmpty()) {
            item(key = "browse_loading", contentType = "loading_indicator") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
        }

        state.error?.let { error ->
            item(key = "browse_error", contentType = "error_banner") {
                BrowseErrorBanner(
                    error = error,
                    onRetry = onRefresh,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        if (state.items.isEmpty() && !state.isLoading) {
            item(key = "browse_empty", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.library_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (state.error == null) {
                        WatchRow(
                            label = stringResource(R.string.error_retry),
                            leadingIcon = Icons.Rounded.Refresh,
                            style = WatchRowStyle.Tonal,
                            onClick = onRefresh,
                        )
                    }
                }
            }
        } else {
            items(
                items = state.items,
                key = { it.id },
                contentType = { "collection_row" },
            ) { item ->
                val title = if (item.isLocalRandomMix) {
                    stringResource(R.string.random_mix_title)
                } else {
                    item.name
                }
                val subtitle = item.status?.toLocalizedText() ?: run {
                    // The server does not always give a count: 0 means unknown until it is opened.
                    val countText = if (item.trackCount > 0) {
                        pluralStringResource(
                            R.plurals.library_track_count,
                            item.trackCount,
                            item.trackCount,
                        )
                    } else {
                        null
                    }
                    val sizeText = if (item.estimatedBytes > 0L) formatBytes(item.estimatedBytes) else null
                    listOfNotNull(sizeText, countText).joinToString(" · ").ifEmpty { null }
                }

                WatchRow(
                    label = title,
                    secondaryLabel = subtitle,
                    onClick = { onCollectionClick(item.id) },
                    labelMaxLines = 1,
                    secondaryMaxLines = 1,
                    leadingContent = {
                        if (item.isLocalRandomMix) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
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
                                sizeDp = 40.dp,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        }
                    },
                    trailing = if (item.pinned) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }

            if (state.remainingCount > 0) {
                item(key = "browse_show_more", contentType = "show_more_button") {
                    WatchRow(
                        label = pluralStringResource(
                            R.plurals.show_more_remaining,
                            state.remainingCount,
                            state.remainingCount,
                        ),
                        onClick = onShowMore,
                        style = WatchRowStyle.Outlined,
                        modifier = Modifier.transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySegmentBar(
    selected: BrowseCategory,
    onSelect: (BrowseCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrowseCategory.entries.forEach { category ->
            val isSelected = selected == category
            val shape = RoundedCornerShape(16.dp)
            val contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(shape)
                    .then(
                        if (isSelected) {
                            Modifier.background(auroraGradient())
                        } else {
                            Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        },
                    )
                    .semantics {
                        this.selected = isSelected
                    }
                    .clickable(role = Role.Tab) { onSelect(category) }
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = category.icon(),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(category.labelRes()),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun BrowseErrorBanner(
    error: UiError,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    transformation: SurfaceTransformation? = null,
) {
    WatchCard(
        modifier = modifier,
        transformation = transformation,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(error.messageRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            when (error.action) {
                UiAction.Retry -> Button(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(text = stringResource(R.string.error_retry))
                }

                UiAction.SignInAgain -> Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(text = stringResource(R.string.error_sign_in_again))
                }

                null -> Unit
            }
        }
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
