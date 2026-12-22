package com.example.jellywrist.data.net

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holder of the current certificate pin, read at every TLS handshake.
 *
 * Exists to break a circular dependency: the HTTP client needs the pins, but the settings
 * repository must not be consulted (DataStore, I/O) in the middle of a TLS handshake.
 * [pins] is hydrated at startup and then on every settings change
 * (see `JellyWristApp`). `@Volatile` is enough for reads: frequent reads, rare writes.
 */
@Singleton
class PinRegistry @Inject constructor() {

    @Volatile
    var pins: Set<String> = emptySet()
        private set

    /**
     * Records the accepted fingerprint — the settings collector calls this on every
     * emission, normalizing to lowercase hex without separators (the format of [PinningTrustManager]).
     */
    @Synchronized
    fun update(pinnedSha256: String?) {
        pins = if (pinnedSha256.isNullOrBlank()) {
            emptySet()
        } else {
            setOf(pinnedSha256.lowercase().replace(":", "").replace(" ", ""))
        }
    }
}
