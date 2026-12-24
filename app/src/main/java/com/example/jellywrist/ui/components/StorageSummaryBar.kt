package com.example.jellywrist.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import com.example.jellywrist.R

/**
 * Compact horizontal storage summary (`Used / Quota`, progress bar, `Free on watch`)
 * used on Hub and Sync screens without colliding with `TimeText`.
 */
@Composable
fun StorageSummaryBar(
    usedBytes: Long,
    quotaBytes: Long,
    availableDiskBytes: Long,
    modifier: Modifier = Modifier,
    statusLabel: String? = null,
) {
    val overQuota = quotaBytes > 0L && usedBytes > quotaBytes
    // Read through a State: the indicator keeps its first lambda, and a plain value captured there
    // would leave the bar as it was before the storage figures were loaded.
    val fraction by rememberUpdatedState(
        if (quotaBytes <= 0L) 0f else (usedBytes.toFloat() / quotaBytes).coerceIn(0f, 1f),
    )
    val indicatorBrush = if (overQuota) {
        SolidColor(MaterialTheme.colorScheme.error)
    } else {
        SolidColor(MaterialTheme.colorScheme.primary)
    }
    val trackBrush = SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "${formatBytes(usedBytes)} / ${formatBytes(quotaBytes)}",
            style = MaterialTheme.typography.labelLarge,
            color = if (overQuota) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            colors = ProgressIndicatorDefaults.colors(
                indicatorBrush = indicatorBrush,
                trackBrush = trackBrush,
                overflowTrackBrush = trackBrush,
                disabledIndicatorBrush = trackBrush,
                disabledTrackBrush = trackBrush,
                disabledOverflowTrackBrush = trackBrush,
            ),
        )
        Text(
            text = stringResource(R.string.settings_available, formatBytes(availableDiskBytes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!statusLabel.isNullOrBlank()) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
