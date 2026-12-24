package com.example.jellywrist.sync

import androidx.work.NetworkType
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.data.settings.SyncSettings
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualSyncPolicyTest {

    @Test
    fun `every authorized manual pass resumes Media3 before sync`() = runTest {
        val cases = listOf(
            Triple(true, false, false),
            Triple(false, true, false),
            Triple(false, false, true),
        )

        cases.forEach { (granted, unmetered, allowMetered) ->
            val events = mutableListOf<String>()
            val result = runManualSync(
                batteryWarningRequired = false,
                highBandwidthGranted = granted,
                unmeteredAlready = unmetered,
                allowMetered = allowMetered,
                allowLowBattery = false,
                onBatteryConsentRequired = { events += "battery" },
                onConsentRequired = { events += "consent" },
                resumeDownloads = { events += "resume" },
                executeSync = { events += "sync"; SyncOutcome.SUCCESS },
            )

            assertEquals(SyncOutcome.SUCCESS, result)
            assertEquals(listOf("resume", "sync"), events)
        }
    }

    @Test
    fun `metered manual pass stops successfully until consent`() = runTest {
        var consentRequired = false
        var resumed = false
        var executed = false

        val result = runManualSync(
            batteryWarningRequired = false,
            highBandwidthGranted = false,
            unmeteredAlready = false,
            allowMetered = false,
            allowLowBattery = false,
            onBatteryConsentRequired = { error("battery consent should not be requested") },
            onConsentRequired = { consentRequired = true },
            resumeDownloads = { resumed = true },
            executeSync = { executed = true; SyncOutcome.SUCCESS },
        )

        assertNull(result)
        assertTrue(consentRequired)
        assertFalse(resumed)
        assertFalse(executed)
    }

    @Test
    fun `low battery manual pass stops before resuming downloads until consent`() = runTest {
        val events = mutableListOf<String>()

        val result = runManualSync(
            batteryWarningRequired = true,
            highBandwidthGranted = true,
            unmeteredAlready = true,
            allowMetered = false,
            allowLowBattery = false,
            onBatteryConsentRequired = { events += "battery" },
            onConsentRequired = { events += "metered" },
            resumeDownloads = { events += "resume" },
            executeSync = { events += "sync"; SyncOutcome.SUCCESS },
        )

        assertNull(result)
        assertEquals(listOf("battery"), events)
    }

    @Test
    fun `explicit low battery consent authorizes queue resumption`() = runTest {
        val events = mutableListOf<String>()

        val result = runManualSync(
            batteryWarningRequired = true,
            highBandwidthGranted = true,
            unmeteredAlready = true,
            allowMetered = false,
            allowLowBattery = true,
            onBatteryConsentRequired = { events += "battery" },
            onConsentRequired = { events += "metered" },
            resumeDownloads = { events += "resume" },
            executeSync = { events += "sync"; SyncOutcome.SUCCESS },
        )

        assertEquals(SyncOutcome.SUCCESS, result)
        assertEquals(listOf("resume", "sync"), events)
    }

    @Test
    fun `automatic constraints retain charging and unmetered policy`() {
        val constraints = automaticSyncConstraints(
            SyncSettings(
                quotaBytes = 1,
                requiresCharging = true,
                unmeteredOnly = true,
                periodicityHours = 24,
                pinnedCertificateSha256 = null,
            ),
        )

        assertTrue(constraints.requiresCharging())
        assertEquals(NetworkType.UNMETERED, constraints.requiredNetworkType)
    }

    @Test
    fun `by default an automatic sync waits for neither the charger nor Wi-Fi`() {
        val constraints = automaticSyncConstraints(SyncSettings.DEFAULT)

        assertFalse(constraints.requiresCharging())
        assertEquals(NetworkType.CONNECTED, constraints.requiredNetworkType)
    }

    // ── Worker pass ─────────────────────────────────────────────────────────

    @Test
    fun `a pass without a session is skipped and never shown as a failure`() = runTest {
        // The periodic job is armed at process start, so on a new install it runs before the
        // first sign-in. It used to leave "Sync failed" on Home for the user who then signed in.
        for (manual in listOf(false, true)) {
            val states = mutableListOf<SyncState>()

            val result = runWorkerPass(signedIn = false, manual = manual, setState = { states += it }) {
                error("no pass without a session")
            }

            assertEquals(WorkOutcome.SUCCESS, result)
            assertEquals(listOf(SyncState.IDLE), states)
        }
    }

    @Test
    fun `a pass reports its state from start to end`() = runTest {
        val expected = mapOf(
            SyncOutcome.SUCCESS to listOf(SyncState.SYNCING, SyncState.IDLE),
            SyncOutcome.PARTIAL to listOf(SyncState.SYNCING, SyncState.IDLE),
            SyncOutcome.PAUSED to listOf(SyncState.SYNCING, SyncState.PAUSED),
            SyncOutcome.FAILED to listOf(SyncState.SYNCING, SyncState.FAILED),
            // Consent needed: the pass has already set PAUSED itself.
            null to listOf(SyncState.SYNCING),
        )
        for ((outcome, expectedStates) in expected) {
            val states = mutableListOf<SyncState>()

            runWorkerPass(signedIn = true, manual = true, setState = { states += it }) { outcome }

            assertEquals(expectedStates, states)
        }
    }

    @Test
    fun `a pass that throws is a failure, and only an automatic one is retried`() = runTest {
        for ((manual, expected) in listOf(true to WorkOutcome.FAILURE, false to WorkOutcome.RETRY)) {
            val states = mutableListOf<SyncState>()

            val result = runWorkerPass(signedIn = true, manual = manual, setState = { states += it }) {
                throw IOException("test")
            }

            assertEquals(expected, result)
            assertEquals(listOf(SyncState.SYNCING, SyncState.FAILED), states)
        }
    }

    @Test
    fun `a pass stopped by the system is paused and the cancellation goes on`() = runTest {
        val states = mutableListOf<SyncState>()
        var propagated = false

        try {
            runWorkerPass(signedIn = true, manual = false, setState = { states += it }) {
                throw CancellationException("test")
            }
        } catch (_: CancellationException) {
            propagated = true
        }

        assertTrue(propagated)
        assertEquals(listOf(SyncState.SYNCING, SyncState.PAUSED), states)
    }

    // ── Worker result mapping ───────────────────────────────────────────────

    @Test
    fun `a failed manual run is reported instead of silently retried`() {
        // A manual pass that fails used to return Result.retry(), which hands it to
        // WorkManager's one-hour exponential backoff. The user, who had just tapped sync,
        // saw nothing happen and no reason why.
        assertEquals(WorkOutcome.FAILURE, workOutcomeFor(SyncOutcome.FAILED, manual = true))
    }

    @Test
    fun `a failed automatic run is retried with backoff`() {
        assertEquals(WorkOutcome.RETRY, workOutcomeFor(SyncOutcome.FAILED, manual = false))
    }

    @Test
    fun `a pass awaiting consent is not a failure`() {
        assertEquals(WorkOutcome.SUCCESS, workOutcomeFor(null, manual = true))
    }

    @Test
    fun `a partial pass succeeds`() {
        assertEquals(WorkOutcome.SUCCESS, workOutcomeFor(SyncOutcome.PARTIAL, manual = true))
    }

    @Test
    fun `an interrupted pass succeeds because it will resume`() {
        assertEquals(WorkOutcome.SUCCESS, workOutcomeFor(SyncOutcome.PAUSED, manual = false))
    }
}
