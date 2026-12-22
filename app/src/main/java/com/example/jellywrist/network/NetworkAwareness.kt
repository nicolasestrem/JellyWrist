package com.example.jellywrist.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.data.settings.SettingsRepository
import com.example.jellywrist.sync.SyncPreconditions
import com.example.jellywrist.util.SyncTrace
import com.google.android.horologist.networks.data.NetworkType
import com.google.android.horologist.networks.highbandwidth.HighBandwidthNetworkMediator
import com.google.android.horologist.networks.request.HighBandwidthRequest
import com.google.android.horologist.networks.status.NetworkRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * Network observation and download queue orchestration (PLAN.md §8 task 12).
 *
 * Built on Horologist `network-awareness` (REQ-007):
 * - [NetworkRepository] observes the watch's active networks (Wi-Fi / cell / BT proxy);
 * - [HighBandwidthNetworkMediator] **explicitly acquires** Wi-Fi for manual sync —
 *   essential because Wear OS does not turn on Wi-Fi spontaneously and would otherwise
 *   let sync crawl over the phone's Bluetooth proxy (PLAN.md §4.3).
 *
 * Transitions are translated by [NetworkPolicy] (pure, JVM-tested) and applied to
 * [TrackDownloader]: lossless pause and HTTP Range resume (DEC-005).
 */
@Singleton
class NetworkAwareness @Inject constructor(
    private val networkRepository: NetworkRepository,
    private val highBandwidthMediator: HighBandwidthNetworkMediator,
    /**
     * [dagger.Lazy]: this singleton is injected into the Application, and constructing
     * the concrete downloader pulls in Media3's `DownloadManager` + `SimpleCache` —
     * work that has no business inside `Application.onCreate` on the main thread. The
     * first network decision (always on [appScope]) constructs it instead.
     */
    private val downloader: dagger.Lazy<TrackDownloader>,
    private val settingsRepository: SettingsRepository,
    private val appScope: CoroutineScope,
    @ApplicationContext private val context: Context,
) : SyncPreconditions {

    private val _isUnmetered = MutableStateFlow(false)

    /** `true` when the active network is unmetered (Wi-Fi). Consumed by the Sync UI. */
    val isUnmetered: StateFlow<Boolean> = _isUnmetered.asStateFlow()

    /** Last applied policy action, exposed for diagnostics/UI. */
    private val _lastAction = MutableStateFlow(NetworkPolicy.Action.CONTINUE)
    val lastAction: StateFlow<NetworkPolicy.Action> = _lastAction.asStateFlow()

    // -- Battery and settings state, updated by the flows below ----------------------

    private val _isCharging = MutableStateFlow(false)

    /**
     * `true` when the watch is charging or full, ignoring dips shorter than [UNDOCK_GRACE_S]
     * (see [withUndockGrace]).
     */
    val isCharging: StateFlow<Boolean> = _isCharging.asStateFlow()

    /**
     * `true` while a manual, user-authorised pass owns the queue.
     *
     * REQ-007 lifts the charging constraint for manual sync, but the charging observer did
     * not know that and paused the queue the manual pass had just resumed. Set when the
     * worker resumes downloads, cleared once the queue has drained.
     */
    private val _manualRunActive = MutableStateFlow(false)

    // Strict until the stored settings are read, whatever their defaults: a user who asked for
    // Wi-Fi only must not see a download start on another network in the meantime.
    private val _requiresCharging = MutableStateFlow(true)
    private val _unmeteredOnly = MutableStateFlow(true)
    private val _batteryLevel = MutableStateFlow(100)

    /** Last charging state as reported, without the grace: the low-battery warning needs it. */
    @Volatile private var chargingNow = false

    /** First network emission: a false->false transition must not let Media3 resume
     *  on a metered network. */
    private var firstNetworkEmission = true

    /** Starts observation; idempotent via [started]. Called at app startup. */
    fun start() {
        if (!started.compareAndSet(false, true)) return

        // ── Network observation ─────────────────────────────────────────────

        networkRepository.networkStatus
            .map { networks ->
                val info = networks.activeNetwork?.networkInfo
                info?.type == NetworkType.Wifi && info.metered != true
            }
            .onEach { unmetered ->
                val was = _isUnmetered.value
                _isUnmetered.value = unmetered
                val raw = if (firstNetworkEmission) {
                    firstNetworkEmission = false
                    if (!unmetered) NetworkPolicy.Action.PAUSE_DOWNLOADS
                    else NetworkPolicy.Action.CONTINUE
                } else {
                    NetworkPolicy.decide(
                        wasUnmetered = was,
                        isUnmetered = unmetered,
                        syncRunning = true,
                        manualRequested = false,
                    )
                }
                // Honor the "Wi-Fi only" setting
                val action = if (!_unmeteredOnly.value &&
                    (raw == NetworkPolicy.Action.PAUSE_DOWNLOADS ||
                     raw == NetworkPolicy.Action.RESUME_DOWNLOADS)) {
                    NetworkPolicy.Action.CONTINUE
                } else { raw }
                apply(action)
            }
            .launchIn(appScope)

        combine(
            settingsRepository.settings.map { it.requiresCharging },
            settingsRepository.settings.map { it.unmeteredOnly },
        ) { requires, unmeteredOnly ->
            val wasOnly = _unmeteredOnly.value
            val requiredCharging = _requiresCharging.value
            _requiresCharging.value = requires
            _unmeteredOnly.value = unmeteredOnly
            // A condition that may have paused the queue was turned off: resume downloads
            // immediately so toggling the setting takes effect without waiting. [apply]
            // still honours the other condition.
            val wifiLifted = wasOnly && !unmeteredOnly && !_isUnmetered.value
            val chargingLifted = requiredCharging && !requires
            if (wifiLifted || chargingLifted) {
                apply(NetworkPolicy.Action.RESUME_DOWNLOADS)
            }
        }.launchIn(appScope)
        // ── Battery protection + charging constraint ────────────────────────

        combine(
            observeCharging().withUndockGrace(UNDOCK_GRACE_S.seconds),
            settingsRepository.settings.map { it.requiresCharging },
        ) { charging, requires ->
            _isCharging.value = charging
            // The deduplication in `withUndockGrace` is not cosmetic: ACTION_BATTERY_CHANGED
            // is broadcast constantly, and every single broadcast used to re-issue a pause.
            apply(
                NetworkPolicy.chargingAction(
                    charging = charging,
                    requiresCharging = requires,
                    manualRunActive = _manualRunActive.value,
                ),
            )
        }.launchIn(appScope)

        // A manual pass owns the queue until it has drained. Any snapshot with nothing left
        // to download means the run is over and the ordinary constraints apply again.
        // Resolve [downloader] off the main thread so Application.onCreate never initializes
        // Media3 DownloadManager / SimpleCache synchronously.
        appScope.launch {
            downloader.get().observeProgress().collect { inFlight ->
                if (inFlight.isEmpty()) _manualRunActive.value = false
            }
        }
    }

    // ── Observers ───────────────────────────────────────────────────────────

    private fun observeCharging(): Flow<Boolean> = callbackFlow {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                _batteryLevel.value = if (scale > 0) (level * 100) / scale else 100
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                chargingNow = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                trySend(chargingNow)
            }
        }
        context.registerReceiver(receiver, filter)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    // ── Public API ──────────────────────────────────────────────────────────

    /** Explicitly wakes the download queue when the user authorized manual sync
     *  (REQ-007). Called BEFORE executeSync(). */
    suspend fun resumeDownloads() {
        // The user authorised this pass: the charging constraint must not undo it.
        _manualRunActive.value = true
        downloader.get().resumeAll()
    }

    /**
     * Ends the manual run's ownership of the queue — but only if it left nothing to download.
     *
     * The progress-based clearing above only fires when the queue *changes* to empty. A manual
     * pass that enqueued nothing — an already-synced library, no pins, a failure before the
     * enqueue — leaves the progress flow sitting on the same empty value it held before, so no
     * emission arrives and the override would outlive the run indefinitely, suppressing the
     * REQ-007 constraints for every later automatic pass. That is the case this closes.
     *
     * It must not close any other. `syncPass` returns once the tracks are *registered*, so a
     * pass that enqueued work is still downloading when the worker finishes; releasing the
     * override there would let the charging observer pause the very download the user
     * authorised off the charger. Those runs stay owned until the queue drains
     * ([NetworkPolicy.manualRunEndsWithPass]).
     */
    suspend fun manualRunFinished() {
        val outstanding = runCatching { downloader.get().hasOutstandingWork() }
            .onFailure { SyncTrace.w("could not count outstanding downloads", it) }
            .getOrDefault(true) // on doubt, keep the override: a stuck flag beats a stalled sync
        if (NetworkPolicy.manualRunEndsWithPass(outstanding)) {
            _manualRunActive.value = false
            SyncTrace.i("manual run released the queue: nothing was enqueued")
        } else {
            SyncTrace.i("manual run keeps the queue until it drains")
        }
    }

    /** REQ-007: battery warning before manual sync.
     *  20% threshold — below this, a multi-GB sync risks draining the watch. */
    override fun shouldWarnBeforeManualSync(): Boolean =
        !chargingNow && _batteryLevel.value < 20

    override fun isUnmetered(): Boolean = _isUnmetered.value

    /**
     * Runs [block] under **explicit Wi-Fi acquisition** (manual sync, PLAN.md §4.3).
     */
    suspend fun <T> withHighBandwidth(block: suspend (granted: Boolean) -> T): T =
        highBandwidthMediator.requestHighBandwidthNetwork(HighBandwidthRequest.Wifi).use { lease ->
            val granted = lease.awaitGranted(GRANT_TIMEOUT_S.seconds)
            block(granted)
        }

    // ── Internal ────────────────────────────────────────────────────────────

    private suspend fun apply(action: NetworkPolicy.Action) {
        _lastAction.value = action
        // Battery guard: a network-triggered resume (Wi-Fi->BT->Wi-Fi) must not
        // bypass the charging constraint.
        val effective = when {
            action == NetworkPolicy.Action.RESUME_DOWNLOADS
                && _requiresCharging.value
                && !_isCharging.value
                && !_manualRunActive.value -> NetworkPolicy.Action.CONTINUE
            // Never resume onto a metered network while the user asked for Wi-Fi only.
            action == NetworkPolicy.Action.RESUME_DOWNLOADS
                && _unmeteredOnly.value
                && !_isUnmetered.value
                && !_manualRunActive.value -> NetworkPolicy.Action.CONTINUE
            // An authorised manual run outranks the automatic charging pause (REQ-007).
            action == NetworkPolicy.Action.PAUSE_DOWNLOADS
                && _manualRunActive.value -> NetworkPolicy.Action.CONTINUE
            else -> action
        }
        SyncTrace.i(
            "networkPolicy action=$action effective=$effective charging=${_isCharging.value} " +
                "requiresCharging=${_requiresCharging.value} unmetered=${_isUnmetered.value} " +
                "unmeteredOnly=${_unmeteredOnly.value} manualRun=${_manualRunActive.value}",
        )
        when (effective) {
            NetworkPolicy.Action.PAUSE_DOWNLOADS -> downloader.get().pauseAll()
            NetworkPolicy.Action.RESUME_DOWNLOADS -> downloader.get().resumeAll()
            NetworkPolicy.Action.CONTINUE, NetworkPolicy.Action.WARN_METERED -> Unit
        }
    }

    private companion object {
        val started = java.util.concurrent.atomic.AtomicBoolean(false)
        const val GRANT_TIMEOUT_S = 20

        /** Observed dips last about 3 s; a real undocking costs 30 s of extra downloading. */
        const val UNDOCK_GRACE_S = 30
    }
}
