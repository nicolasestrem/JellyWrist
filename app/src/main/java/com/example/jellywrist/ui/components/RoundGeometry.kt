package com.example.jellywrist.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Geometry of the round screens (DEC-022). Pure functions, in pixels.
 *
 * Screens are drawn for a [REFERENCE_DIAMETER] px display and scale with the real one.
 */
internal const val REFERENCE_DIAMETER = 466f

/** Size factor of a list row whose centre is [distance] away from the middle of the screen. */
internal fun curveScale(distance: Float, screenDiameter: Float, strength: Float): Float =
    1f / (1f + strength * abs(distance) * REFERENCE_DIAMETER / screenDiameter)

/**
 * Drawn distance from the middle for a row laid out at [distance]: beyond the rows next to the
 * middle one, rows shrink and close up, so that one more fits before the edge.
 */
internal fun curveDistance(distance: Float, screenDiameter: Float): Float {
    val near = NEAR_ROWS * screenDiameter / REFERENCE_DIAMETER
    val beyond = abs(distance) - near
    return if (beyond <= 0f) distance else (near + beyond * FAR_ROWS_SPACING) * sign(distance)
}

/** Where a list row is drawn on the curve. */
internal data class RowOnCurve(
    /** Pixels from the middle of the screen to the middle of the row; negative above. */
    val distance: Float,
    /** Pixels between where the list laid the row out and where it is drawn. */
    val shift: Float,
    /** Share of its laid out height that the row keeps, so that closed-up rows do not overlap. */
    val squeeze: Float,
)

/** Moves a row of [height] pixels, laid out at [laidOutAt] from the middle, onto the curve. */
internal fun rowOnCurve(laidOutAt: Float, height: Float, screenDiameter: Float): RowOnCurve {
    val distance = curveDistance(laidOutAt, screenDiameter)
    val top = curveDistance(laidOutAt - height / 2f, screenDiameter)
    val bottom = curveDistance(laidOutAt + height / 2f, screenDiameter)
    return RowOnCurve(
        distance = distance,
        shift = distance - laidOutAt,
        squeeze = if (height > 0f) (bottom - top) / height else 1f,
    )
}

/** Size factor of a round cover drawn at [distance]: like [curveScale], then shrinking faster. */
internal fun coverScale(distance: Float, screenDiameter: Float): Float {
    val pixels = abs(distance) * REFERENCE_DIAMETER / screenDiameter
    val near = 1f / (1f + COVER_SHRINK * pixels.coerceAtMost(NEAR_ROWS))
    val beyond = (pixels - NEAR_ROWS).coerceAtLeast(0f)
    return (near - FAR_COVER_SHRINK * beyond).coerceAtLeast(MIN_COVER_SCALE)
}

/** Opacity of a list row's text drawn at [distance]: the middle row stands out. */
internal fun curveAlpha(distance: Float, screenDiameter: Float): Float =
    (1f - 0.0016f * abs(distance) * REFERENCE_DIAMETER / screenDiameter).coerceIn(0.5f, 1f)

/**
 * Horizontal centre of a round cover of [coverSize] resting against the left curve of the screen,
 * [distance] above or below the middle. [margin] is kept between the cover and the screen edge.
 */
internal fun curveCoverCentre(
    distance: Float,
    screenDiameter: Float,
    coverSize: Float,
    margin: Float,
): Float {
    val screenRadius = screenDiameter / 2f
    val orbit = screenRadius - margin - coverSize / 2f
    return screenRadius - sqrt((orbit * orbit - distance * distance).coerceAtLeast(0f))
}

/**
 * Fraction of the progress ring at a touch point, clockwise from the top.
 * [x] and [y] are relative to the centre of the ring.
 */
internal fun ringFraction(x: Float, y: Float): Float {
    val turn = atan2(x, -y) / (2f * PI.toFloat())
    return if (turn < 0f) turn + 1f else turn
}

/**
 * Whether a touch may start a seek: on the ring, but not on its left side, where swiping right
 * goes back.
 */
internal fun startsRingSeek(x: Float, y: Float, screenRadius: Float, band: Float): Boolean {
    val onRing = hypot(x, y) >= screenRadius - band
    return onRing && ringFraction(x, y) !in BACK_SWIPE_ZONE
}

/** Media position for a ring [fraction]; safe on out-of-range and non-finite input. */
internal fun seekPositionForFraction(fraction: Float, durationMs: Long): Long {
    if (durationMs <= 0L) return 0L

    val clampedFraction = fraction.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
    return (clampedFraction * durationMs).toLong().coerceIn(0L, durationMs)
}

private val BACK_SWIPE_ZONE = 0.62f..0.88f

/** Distance of the rows next to the middle one, in pixels of the drawings. */
private const val NEAR_ROWS = 122f
private const val FAR_ROWS_SPACING = 0.65f
private const val COVER_SHRINK = 0.00375f
private const val FAR_COVER_SHRINK = 0.005f
private const val MIN_COVER_SCALE = 0.2f
