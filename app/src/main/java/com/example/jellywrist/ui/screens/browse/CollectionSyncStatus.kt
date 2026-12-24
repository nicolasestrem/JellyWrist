package com.example.jellywrist.ui.screens.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.jellywrist.R

/** Progress of a collection kept on the watch. */
@Immutable
sealed interface CollectionSyncStatus {
    @Immutable
    data class Ready(val ready: Int, val total: Int) : CollectionSyncStatus

    @Immutable
    data class Downloading(val done: Int, val total: Int) : CollectionSyncStatus

    @Immutable
    data object WaitingForSpace : CollectionSyncStatus

    @Immutable
    data class Errors(val count: Int) : CollectionSyncStatus

    @Immutable
    data class Queued(val done: Int, val total: Int) : CollectionSyncStatus
}

@Composable
internal fun CollectionSyncStatus.toLocalizedText(): String = when (this) {
    is CollectionSyncStatus.Ready -> pluralStringResource(R.plurals.status_ready_fraction, ready, ready, total)
    is CollectionSyncStatus.Downloading -> stringResource(R.string.status_downloading_fraction, done, total)
    CollectionSyncStatus.WaitingForSpace -> stringResource(R.string.status_waiting_space)
    is CollectionSyncStatus.Errors -> pluralStringResource(R.plurals.status_errors_count, count, count)
    is CollectionSyncStatus.Queued -> pluralStringResource(R.plurals.status_ready_fraction, done, done, total)
}
