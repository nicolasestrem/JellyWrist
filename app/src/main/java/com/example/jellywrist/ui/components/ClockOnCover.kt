package com.example.jellywrist.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.TimeText

/** The curved clock without its black band, [inset] away from the screen edge. */
@Composable
fun ClockOnCover(inset: Dp = 2.dp) {
    TimeText(backgroundColor = Color.Transparent, contentPadding = PaddingValues(top = inset))
}
