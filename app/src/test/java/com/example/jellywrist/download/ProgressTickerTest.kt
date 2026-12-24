package com.example.jellywrist.download

import org.junit.Assert.assertEquals
import org.junit.Test

/** Media3 reports state changes only, so the ticker is what moves the percentages in between. */
class ProgressTickerTest {

    private val scheduled = ArrayDeque<() -> Unit>()
    private var transferring = true
    private var refreshes = 0

    private val ticker: ProgressTicker = ProgressTicker(schedule = { scheduled.addLast(it) }, refresh = ::refresh)

    private fun refresh() {
        refreshes++
        ticker.onSnapshot(transferring)
    }

    private fun runNext() = scheduled.removeFirst().invoke()

    @Test
    fun `keeps refreshing while something downloads and stops when nothing does`() {
        ticker.onSnapshot(transferring = true)

        runNext()
        runNext()
        assertEquals(2, refreshes)

        transferring = false
        runNext()
        assertEquals(3, refreshes)
        assertEquals("nothing left to refresh", 0, scheduled.size)
    }

    @Test
    fun `an idle queue is never polled`() {
        ticker.onSnapshot(transferring = false)

        assertEquals(0, scheduled.size)
    }

    @Test
    fun `state changes between two refreshes do not add timers`() {
        repeat(5) { ticker.onSnapshot(transferring = true) }

        assertEquals(1, scheduled.size)
    }
}
