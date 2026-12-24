package com.example.jellywrist.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class RoundGeometryTest {

    @Test
    fun `seek position clamps normalized fraction to media duration`() {
        assertEquals(0L, seekPositionForFraction(-0.25f, durationMs = 10_000L))
        assertEquals(5_000L, seekPositionForFraction(0.5f, durationMs = 10_000L))
        assertEquals(10_000L, seekPositionForFraction(1.25f, durationMs = 10_000L))
        assertEquals(0L, seekPositionForFraction(Float.NaN, durationMs = 10_000L))
        assertEquals(0L, seekPositionForFraction(0.5f, durationMs = 0L))
    }

    @Test
    fun `ring fraction runs clockwise from the top`() {
        assertEquals(0f, ringFraction(0f, -200f), 0.001f)
        assertEquals(0.25f, ringFraction(200f, 0f), 0.001f)
        assertEquals(0.5f, ringFraction(0f, 200f), 0.001f)
        assertEquals(0.75f, ringFraction(-200f, 0f), 0.001f)
    }

    @Test
    fun `seeking starts on the ring only, and never where a swipe goes back`() {
        val radius = 233f
        val band = 40f
        assertTrue("top", startsRingSeek(0f, -225f, radius, band))
        assertTrue("right", startsRingSeek(225f, 0f, radius, band))
        assertTrue("bottom", startsRingSeek(0f, 225f, radius, band))
        assertFalse("left edge", startsRingSeek(-225f, 0f, radius, band))
        assertFalse("middle", startsRingSeek(100f, 0f, radius, band))
    }

    @Test
    fun `list rows are largest in the middle and symmetric`() {
        assertEquals(1f, curveScale(0f, SCREEN, 0.004f), 0f)
        assertEquals(1f, coverScale(0f, SCREEN), 0f)
        assertEquals(1f, curveAlpha(0f, SCREEN), 0f)
        assertEquals(coverScale(-150f, SCREEN), coverScale(150f, SCREEN), 0f)
        val scales = (0..230 step 10).map { coverScale(it.toFloat(), SCREEN) }
        assertEquals(scales.sortedDescending(), scales)
    }

    @Test
    fun `rows keep the same look on a smaller screen`() {
        assertEquals(coverScale(150f, SCREEN), coverScale(75f, SCREEN / 2), 0.0001f)
        assertEquals(curveScale(150f, SCREEN, 0.004f), curveScale(75f, SCREEN / 2, 0.004f), 0.0001f)
        assertEquals(curveDistance(200f, SCREEN), curveDistance(100f, SCREEN / 2) * 2, 0.001f)
    }

    @Test
    fun `touch areas of the rows follow the covers without covering their neighbours`() {
        for (offset in 0..ROW step 2) {
            val rows = (-2..2).map { row ->
                rowOnCurve((row * ROW + offset - ROW / 2).toFloat(), ROW.toFloat(), SCREEN)
            }
            rows.zipWithNext { above, below ->
                val overlap = above.distance + above.squeeze * ROW / 2 - (below.distance - below.squeeze * ROW / 2)
                assertTrue("overlap of $overlap at offset $offset", overlap <= 12f)
            }
        }
        assertEquals(RowOnCurve(distance = 0f, shift = 0f, squeeze = 1f), rowOnCurve(0f, 122f, SCREEN))
    }

    @Test
    fun `covers stay on the screen and never overlap while scrolling`() {
        for (offset in 0..ROW step 2) {
            val covers = (-2..2).map { row ->
                val y = curveDistance((row * ROW + offset - ROW / 2).toFloat(), SCREEN)
                val size = COVER * coverScale(y, SCREEN)
                Triple(curveCoverCentre(y, SCREEN, size, margin = 14f) - SCREEN / 2, y, size)
            }
            covers.zipWithNext { above, below ->
                val gap = hypot(below.first - above.first, below.second - above.second)
                assertTrue("overlap at offset $offset", gap >= (above.third + below.third) / 2)
            }
            covers.filter { (_, y, size) -> kotlin.math.abs(y) <= SCREEN / 2 - 14f - size / 2 }
                .forEach { (x, y, size) ->
                    assertTrue("off screen at offset $offset", hypot(x, y) + size / 2 <= SCREEN / 2 - 13.9f)
                }
        }
    }

    private companion object {
        const val SCREEN = REFERENCE_DIAMETER
        const val ROW = 122
        const val COVER = 140f
    }
}
