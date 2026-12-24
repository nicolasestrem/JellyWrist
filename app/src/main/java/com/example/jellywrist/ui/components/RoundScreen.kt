package com.example.jellywrist.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.example.jellywrist.ui.theme.coverScrim
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Smallest touch target on Wear OS (WO-V2). */
internal val MinTouchTarget = 48.dp

/** Converts the drawings' pixels (466 px wide screen, DEC-022) to this screen's size. */
@Immutable
data class RoundMetrics(val diameter: Dp) {
    fun size(px: Int): Dp = diameter * (px / REFERENCE_DIAMETER)

    /** Like [size], never smaller than a comfortable touch target. */
    fun touch(px: Int): Dp = size(px).coerceAtLeast(MinTouchTarget)
}

@Composable
fun rememberRoundMetrics(): RoundMetrics {
    val widthPx = LocalWindowInfo.current.containerSize.width
    val density = LocalDensity.current
    return remember(widthPx, density) { RoundMetrics(with(density) { widthPx.toDp() }) }
}

/** Places the centre of a component at a point of the screen, whatever the component's size. */
@Stable
private data class CentreAt(private val xFraction: Float, private val yFraction: Float) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset =
        IntOffset(
            x = (space.width * xFraction - size.width / 2f).roundToInt(),
            y = (space.height * yFraction - size.height / 2f).roundToInt(),
        )
}

/**
 * Centres a component on ([x], [y]), in pixels of the 466 px drawings, inside a box as wide as the
 * screen and [height] pixels high.
 */
internal fun centreAt(x: Float, y: Float, height: Float = REFERENCE_DIAMETER): Alignment =
    CentreAt(x / REFERENCE_DIAMETER, y / height)

/**
 * Centres a component on a circle of [radius] around the middle of the screen.
 * [angle] is in degrees from the bottom, positive to the right.
 */
internal fun onArc(radius: Float, angle: Float): Alignment {
    val radians = angle * PI.toFloat() / 180f
    val centre = REFERENCE_DIAMETER / 2f
    return centreAt(centre + radius * sin(radians), centre + radius * cos(radians))
}

/**
 * Cover art filling the round screen, darkened so that white text stays readable on it.
 * Without a cover, a soft halo keeps the screen from looking broken.
 */
@Composable
fun CoverBackdrop(url: String?, modifier: Modifier = Modifier) {
    val halo = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier
            .fillMaxSize()
            .background(remember(halo) { Brush.radialGradient(listOf(halo, Color.Black)) }),
    ) {
        if (url != null) {
            JellyArtwork(url = url, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(coverScrim()))
        }
    }
}

/** Centred title and one line under it, [top] pixels (of the drawings) below the top edge. */
@Composable
fun BoxScope.RoundTitle(
    title: String,
    subtitle: String?,
    top: Int,
    metrics: RoundMetrics,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1,
) {
    // Smaller screens get smaller letters, or two lines would reach the button below.
    val fit = (metrics.diameter / REFERENCE_WIDTH).coerceAtMost(1f)
    val subtitleStyle = MaterialTheme.typography.bodyMedium
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(y = metrics.size(top))
            .width(metrics.size(TITLE_WIDTH))
            .then(modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = titleStyle,
            fontSize = titleStyle.fontSize * fit,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = subtitleStyle,
                fontSize = subtitleStyle.fontSize * fit,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = subtitleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Width of the screen of the drawings. */
private val REFERENCE_WIDTH = 233.dp

private const val TITLE_WIDTH = 330
