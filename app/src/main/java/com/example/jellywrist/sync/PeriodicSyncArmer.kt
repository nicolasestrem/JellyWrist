package com.example.jellywrist.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Port for arming the periodic sync: [SyncScheduler] needs WorkManager and an Android
 * `Context`, so callers that must stay JVM-testable depend on this instead.
 *
 * Arming is idempotent ([SyncScheduler.schedulePeriodic] enqueues with the `UPDATE` policy).
 */
fun interface PeriodicSyncArmer {
    suspend fun arm()
}

/** Stable watch-local sync blocker identifiers surfaced when explicit user consent is needed. */
object SyncBlockers {
    const val METERED_CONFIRMATION_REQUIRED = "metered_confirmation_required"
    const val LOW_BATTERY_CONFIRMATION_REQUIRED = "low_battery_confirmation_required"
}

/**
 * Port for scheduling immediate or automatic sync runs without depending directly on WorkManager.
 */
interface SyncControl {
    /** See [SyncScheduler.syncNow]. */
    suspend fun syncNow(allowMetered: Boolean = false, allowLowBattery: Boolean = false)

    /** See [SyncScheduler.scheduleAutomaticOneShot]. */
    suspend fun scheduleAutomaticOneShot()

    /** Reactive stream of the active sync blocker, or `null` when none is active. */
    fun observeSyncBlocker(): Flow<String?> = emptyFlow()
}
