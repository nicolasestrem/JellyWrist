package com.example.jellywrist.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [ForegroundStartGate]: after a watch restart, Android accepts the service start and
 * then throws inside the service, where no caller can catch it.
 */
class ForegroundStartGateTest {

    @Test
    fun `a process whose UI was never shown does not start the service`() {
        assertFalse(ForegroundStartGate(hasBatteryExemption = { false }).allowsStart())
    }

    @Test
    fun `the service may start once the app has been on screen`() {
        val gate = ForegroundStartGate(hasBatteryExemption = { false })

        gate.onUiVisible()

        assertTrue(gate.allowsStart())
    }

    @Test
    fun `an app exempt from battery limits may start the service from the background`() {
        assertTrue(ForegroundStartGate(hasBatteryExemption = { true }).allowsStart())
    }
}
