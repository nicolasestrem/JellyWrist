package com.example.jellywrist.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText

/**
 * Standard scrollable Wear OS screen container.
 *
 * Wraps [ScreenScaffold] + [TransformingLazyColumn] and forwards [ScreenScaffold]'s
 * `contentPadding` (preserving top `TimeText` clearance and bottom bezel clearance)
 * together with rotary crown scroll support (unless disabled via [rotaryScrollEnabled],
 * e.g. on [com.example.jellywrist.ui.screens.player.PlayerScreen] where the rotary crown
 * controls system media volume).
 */
@Composable
fun WatchScreenColumn(
    modifier: Modifier = Modifier,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    horizontalPadding: Dp = 10.dp,
    verticalSpacing: Dp = 6.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    rotaryScrollEnabled: Boolean = true,
    content: TransformingLazyColumnScope.() -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    ScreenScaffold(
        scrollState = listState,
        modifier = modifier,
        timeText = { TimeText() },
    ) { scaffoldPadding ->
        TransformingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = maxOf(scaffoldPadding.calculateStartPadding(layoutDirection), horizontalPadding),
                top = scaffoldPadding.calculateTopPadding(),
                end = maxOf(scaffoldPadding.calculateEndPadding(layoutDirection), horizontalPadding),
                bottom = scaffoldPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            horizontalAlignment = horizontalAlignment,
            rotaryScrollableBehavior = if (rotaryScrollEnabled) {
                RotaryScrollableDefaults.behavior(listState)
            } else {
                null
            },
            content = content,
        )
    }
}
