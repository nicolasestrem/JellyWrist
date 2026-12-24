package com.example.jellywrist.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/**
 * Playback progress around the edge of the screen (DEC-022). Touching the ring and sliding along
 * it seeks; the seek happens when the finger lifts, so a brush against the bezel can be undone by
 * sliding back.
 *
 * [fraction] is read while drawing only: the one-second tick redraws the ring and nothing else.
 *
 * @param onPreview the fraction under the finger, or `null` once it lifts.
 */
@Composable
fun ProgressRing(
    fraction: () -> Float,
    description: String,
    durationMs: Long,
    onPreview: (Float?) -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = durationMs > 0L
    // Read inside the gesture instead of being its keys: a new track must not cancel a slide.
    val currentOnPreview by rememberUpdatedState(onPreview)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentDuration by rememberUpdatedState(durationMs)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(fraction(), 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        onSeek(seekPositionForFraction(target, durationMs))
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val radius = size.width / 2f
                val band = TOUCH_BAND.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = down.position
                    if (!startsRingSeek(start.x - radius, start.y - radius, radius, band)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    var target = ringFraction(start.x - radius, start.y - radius)
                    currentOnPreview(target)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                ?: return@awaitEachGesture
                            target = ringFraction(change.position.x - radius, change.position.y - radius)
                            change.consume()
                            if (!change.pressed) break
                            currentOnPreview(target)
                        }
                        currentOnSeek(seekPositionForFraction(target, currentDuration))
                    } finally {
                        currentOnPreview(null)
                    }
                }
            },
    ) {
        val strokeWidth = STROKE.toPx()
        val inset = strokeWidth / 2f + EDGE.toPx()
        val topLeft = Offset(inset, inset)
        val arcSize = Size(size.width - 2 * inset, size.height - 2 * inset)
        drawArc(
            color = Color.White.copy(alpha = 0.28f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(strokeWidth),
        )
        val sweep = 360f * fraction().coerceIn(0f, 1f)
        if (sweep > 0f) {
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(strokeWidth, cap = StrokeCap.Round),
            )
        }
    }
}

private val STROKE = 5.dp
private val EDGE = 1.dp
private val TOUCH_BAND = 20.dp
