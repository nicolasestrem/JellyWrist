package com.example.jellywrist.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.jellywrist.R
import com.example.jellywrist.data.jellyfin.JellyfinUrls

/**
 * Jellyfin artwork image: loads from the server via Coil, falls back to a local icon.
 *
 * Computes exact pixel size via [LocalDensity] and caches the [ImageRequest] across
 * recompositions via `remember(data, sizePx, crossfade)`. [crossfade] defaults to `false`
 * to keep scrolling rows crisp and jank-free (set `true` for hero artwork).
 */
@Composable
fun JellyImage(
    itemId: String,
    baseUrl: String,
    imageTag: String?,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 40.dp,
    crossfade: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: Painter = painterResource(R.drawable.ic_music_note),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = with(density) { sizeDp.roundToPx().coerceAtLeast(1) }

    val data = remember(baseUrl, itemId, imageTag, sizePx) {
        if (imageTag != null && baseUrl.isNotBlank()) {
            JellyfinUrls.primaryImage(
                baseUrl = baseUrl,
                itemId = itemId,
                tag = imageTag,
                fillWidth = sizePx.coerceAtLeast(200),
            )
        } else {
            null
        }
    }

    val request = remember(context, data, sizePx, crossfade) {
        if (data != null) {
            ImageRequest.Builder(context)
                .data(data)
                .size(sizePx)
                .crossfade(crossfade)
                .build()
        } else {
            null
        }
    }

    AsyncImage(
        model = request,
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        fallback = fallback,
        error = fallback,
        placeholder = fallback,
    )
}

/** Full-screen cover at [url], faded in. Shows nothing until it is loaded, or if it cannot be. */
@Composable
fun JellyArtwork(url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context).data(url).crossfade(true).build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
