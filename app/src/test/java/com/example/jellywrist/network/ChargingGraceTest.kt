package com.example.jellywrist.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * Tests for [withUndockGrace]: a watch sitting on its charger was seen reporting "not charging"
 * for about three seconds now and then, and each of those reports stopped the downloads.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChargingGraceTest {

    private val grace = 30.seconds

    @Test
    fun `a short dip on the charger is not reported`() = runTest {
        val states = flow {
            emit(true)
            delay(60.seconds)
            emit(false)
            delay(3.seconds)
            emit(true)
            delay(60.seconds)
        }.withUndockGrace(grace).toList()

        assertEquals(listOf(true), states)
    }

    @Test
    fun `leaving the charger is reported once the grace has passed`() = runTest {
        val seenAt = mutableListOf<Pair<Boolean, Long>>()

        flow {
            emit(true)
            emit(false)
            delay(120.seconds)
        }.withUndockGrace(grace).collect { seenAt += it to currentTime }

        assertEquals(listOf(true to 0L, false to 30_000L), seenAt)
    }

    @Test
    fun `starting off the charger is reported at once`() = runTest {
        val seenAt = mutableListOf<Pair<Boolean, Long>>()

        flow {
            emit(false)
            delay(5.seconds)
            emit(true)
        }.withUndockGrace(grace).collect { seenAt += it to currentTime }

        assertEquals(listOf(false to 0L, true to 5_000L), seenAt)
    }

    @Test
    fun `repeated identical reports do not restart the grace`() = runTest {
        val seenAt = mutableListOf<Pair<Boolean, Long>>()

        // ACTION_BATTERY_CHANGED repeats the same state constantly.
        flow {
            emit(true)
            repeat(10) {
                emit(false)
                delay(10.seconds)
            }
        }.withUndockGrace(grace).collect { seenAt += it to currentTime }

        assertEquals(listOf(true to 0L, false to 30_000L), seenAt)
    }
}
