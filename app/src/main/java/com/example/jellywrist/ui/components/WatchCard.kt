package com.example.jellywrist.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardColors
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text

/** Visual hierarchy for [WatchRow]. */
enum class WatchRowStyle {
    Primary,
    Tonal,
    Outlined,
}

/** Clickable Wear M3 card wrapper supporting [SurfaceTransformation] inside `TransformingLazyColumn`. */
@Composable
fun WatchCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: CardColors = CardDefaults.cardColors(),
    contentPadding: PaddingValues = CardDefaults.ContentPadding,
    transformation: SurfaceTransformation? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        colors = colors,
        contentPadding = contentPadding,
        transformation = transformation,
        content = content,
    )
}

/** Non-clickable Wear M3 card wrapper supporting [SurfaceTransformation] inside `TransformingLazyColumn`. */
@Composable
fun WatchCard(
    modifier: Modifier = Modifier,
    colors: CardColors = CardDefaults.cardColors(),
    contentPadding: PaddingValues = CardDefaults.ContentPadding,
    transformation: SurfaceTransformation? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = colors,
        contentPadding = contentPadding,
        transformation = transformation,
        content = content,
    )
}

/**
 * Wear M3 list row wrapper built on [Button] / [FilledTonalButton] / [OutlinedButton].
 *
 * Allows multi-line labels by default (`labelMaxLines = 2`) so localized labels wrap cleanly
 * instead of truncating inside fixed-height chips.
 */
@Composable
fun WatchRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    leadingIcon: ImageVector? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    enabled: Boolean = true,
    style: WatchRowStyle = WatchRowStyle.Tonal,
    labelMaxLines: Int = 2,
    secondaryMaxLines: Int = 2,
    transformation: SurfaceTransformation? = null,
) {
    val labelColor = if (style == WatchRowStyle.Primary) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (style == WatchRowStyle.Primary) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconTint = if (style == WatchRowStyle.Primary) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primary
    }

    val rowContent: @Composable RowScope.() -> Unit = {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
        } else if (leadingContent != null) {
            leadingContent()
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = labelColor,
                maxLines = labelMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!secondaryLabel.isNullOrBlank()) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                    maxLines = secondaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }

    when (style) {
        WatchRowStyle.Primary -> Button(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(),
            transformation = transformation,
            content = rowContent,
        )

        WatchRowStyle.Tonal -> FilledTonalButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            colors = ButtonDefaults.filledTonalButtonColors(),
            transformation = transformation,
            content = rowContent,
        )

        WatchRowStyle.Outlined -> OutlinedButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(),
            transformation = transformation,
            content = rowContent,
        )
    }
}
