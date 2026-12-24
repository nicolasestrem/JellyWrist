package com.example.jellywrist.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration

/**
 * Reports "off the charger" only once it has lasted [grace]; "on the charger" passes at once.
 *
 * Watches on their charger were seen reporting "not charging" for about three seconds now and
 * then. Acting on such a dip pauses the queue, which stops the foreground service, and Android
 * refuses to start that service again while the app is not visible (GAP-014).
 *
 * The first value is never held back: an app started off the charger must pause straight away.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<Boolean>.withUndockGrace(grace: Duration): Flow<Boolean> {
    val source = this
    return flow {
        var reported = false
        source.distinctUntilChanged()
            .transformLatest { charging ->
                if (!charging && reported) delay(grace)
                reported = true
                emit(charging)
            }
            .distinctUntilChanged()
            .collect { emit(it) }
    }
}
