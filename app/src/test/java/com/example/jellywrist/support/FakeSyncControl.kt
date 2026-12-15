package com.example.jellywrist.support

import com.example.jellywrist.sync.SyncControl

/**
 * Recording [SyncControl] double for JVM tests that build a [com.example.jellywrist.data.repo.LibraryRepository]
 * without the scheduler behind it: calls are counted instead of reaching WorkManager.
 */
class FakeSyncControl : SyncControl {
    var automaticOneShotCalls = 0
    var syncNowCalls = 0
    var lastAllowMetered: Boolean? = null
    var lastAllowLowBattery: Boolean? = null

    override suspend fun syncNow(allowMetered: Boolean, allowLowBattery: Boolean) {
        syncNowCalls++
        lastAllowMetered = allowMetered
        lastAllowLowBattery = allowLowBattery
    }

    override suspend fun scheduleAutomaticOneShot() {
        automaticOneShotCalls++
    }
}
