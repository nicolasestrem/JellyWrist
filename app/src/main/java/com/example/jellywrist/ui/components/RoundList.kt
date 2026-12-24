package com.example.jellywrist.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText

/**
 * Scrolling list of the round screens (DEC-022), driven by touch and the crown.
 *
 * Rows change size and position with [distanceFromMiddle], read while drawing: scrolling only
 * moves layers and never recomposes or measures a row again.
 */
@Composable
fun RoundList(
    state: LazyListState,
    metrics: RoundMetrics,
    topPadding: Int,
    transparentClock: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    ScreenScaffold(
        scrollState = state,
        timeText = { if (transparentClock) ClockOnCover() else TimeText() },
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .requestFocusOnHierarchyActive()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(state),
                    focusRequester = focusRequester,
                ),
            // The last row can reach the middle, where it is largest.
            contentPadding = PaddingValues(
                top = metrics.size(topPadding),
                bottom = metrics.size(END_PADDING),
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** Pixels between the middle of the screen and where the row [key] is laid out; negative above. */
internal fun LazyListState.distanceFromMiddle(key: Any): Float {
    val info = layoutInfo
    val row = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return Float.MAX_VALUE
    return row.offset + row.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f
}

/** Centred message, action, or both, in a [RoundList]. */
@Composable
fun RoundMessage(
    text: String?,
    metrics: RoundMetrics,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .width(metrics.size(MESSAGE_WIDTH))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (text != null) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null) {
            Button(onClick = onAction, colors = ButtonDefaults.filledTonalButtonColors()) {
                Text(text = actionLabel)
            }
        }
    }
}

private const val END_PADDING = 172
private const val MESSAGE_WIDTH = 340
