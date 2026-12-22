package com.example.jellywrist.sync

import com.example.jellywrist.util.SyncTrace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** A condition the user must agree to before a manual sync consumes anything. */
enum class ConsentPrompt {
    /** Below the battery threshold: a multi-gigabyte pass could flatten the watch (REQ-007). */
    Battery,

    /** The active network is metered — on Wear OS usually the phone's Bluetooth proxy. */
    Metered,
}

/**
 * The conditions a manual sync must respect, as a port.
 *
 * Exists so the consent ladder is JVM-testable: the production implementation is
 * `NetworkAwareness`, which needs Horologist's network stack and an Android `Context`.
 */
interface SyncPreconditions {

    /** `true` when the active network is unmetered (Wi-Fi). */
    fun isUnmetered(): Boolean

    /** `true` when the battery is low enough that the user should be warned first. */
    fun shouldWarnBeforeManualSync(): Boolean
}

/**
 * The single path from "the user asked for this content" to a running sync.
 *
 * Three call sites wanted it and each did something different: the random-mix picker and the
 * downloads screen each spelled the battery-then-network ladder out by hand, while pinning a
 * collection skipped it and called [SyncControl.scheduleAutomaticOneShot] instead. That last
 * one is the reason "Sync to watch" looked broken: an automatic pass carries the
 * conditions set by the user, then charger **and** unmetered Wi-Fi by default, so the request sat in WorkManager until the
 * watch was next docked — with nothing on screen to say so.
 *
 * A manual pass lifts the charging constraint and asks about anything it would spend. This
 * class is deliberately **not** a singleton: the prompt belongs to the screen that raised it.
 */
class KeepOnWatchCoordinator @Inject constructor(
    private val syncControl: SyncControl,
    private val preconditions: SyncPreconditions,
) {

    private val _prompt = MutableStateFlow<ConsentPrompt?>(null)

    /** The condition currently awaiting an answer, or `null` when nothing is pending. */
    val prompt: StateFlow<ConsentPrompt?> = _prompt.asStateFlow()

    private var allowMetered = false
    private var allowLowBattery = false
    private var pendingOnAuthorized: (suspend () -> Boolean)? = null

    /**
     * Requests a sync now, raising a [prompt] for the first condition that needs consent.
     *
     * When [onAuthorized] is provided, it runs once both Battery and Metered checks pass,
     * immediately before [SyncControl.syncNow]. It must return `true` when the work it just
     * performed produced something to sync, and `false` to skip the sync — a failed or empty
     * random draw must not schedule one (DEC-017). Dismissing any prompt leaves the callback
     * unexecuted, and a callback that throws schedules nothing: the exception propagates to
     * the caller. In all three cases no [SyncControl.syncNow] is requested.
     *
     * Call [confirm] to grant the pending prompt and continue, or [dismiss] to abandon.
     */
    suspend fun request(onAuthorized: (suspend () -> Boolean)? = null) {
        allowMetered = false
        allowLowBattery = false
        pendingOnAuthorized = onAuthorized
        advance()
    }

    /** The user agreed to the pending prompt; carry on to the next condition or to the sync. */
    suspend fun confirm() {
        when (_prompt.value) {
            ConsentPrompt.Battery -> allowLowBattery = true
            ConsentPrompt.Metered -> allowMetered = true
            null -> return
        }
        _prompt.value = null
        advance()
    }

    /** Consent refused: nothing is sent and nothing is scheduled. */
    fun dismiss() {
        _prompt.value = null
        pendingOnAuthorized = null
    }

    private suspend fun advance() {
        if (!allowLowBattery && preconditions.shouldWarnBeforeManualSync()) {
            _prompt.value = ConsentPrompt.Battery
            return
        }
        if (!allowMetered && !preconditions.isUnmetered()) {
            _prompt.value = ConsentPrompt.Metered
            return
        }
        _prompt.value = null
        val onAuthorized = pendingOnAuthorized
        pendingOnAuthorized = null
        // Snapshot the granted flags before the callback: it suspends (a network draw), and a
        // request() arriving while it is suspended resets the fields for its own ladder.
        val grantedMetered = allowMetered
        val grantedLowBattery = allowLowBattery
        val proceed = onAuthorized?.invoke() ?: true
        if (!proceed) {
            SyncTrace.i("keepOnWatch onAuthorized produced nothing to sync; syncNow skipped")
            return
        }
        SyncTrace.i("keepOnWatch requesting sync allowMetered=$grantedMetered allowLowBattery=$grantedLowBattery")
        syncControl.syncNow(allowMetered = grantedMetered, allowLowBattery = grantedLowBattery)
    }
}
