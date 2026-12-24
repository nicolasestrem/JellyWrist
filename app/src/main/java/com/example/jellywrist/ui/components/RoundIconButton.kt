package com.example.jellywrist.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme

/** Look of a [RoundIconButton]. */
enum class RoundButtonStyle {
    /** White: the one main action of a screen. */
    Main,

    /** See-through black, over a cover. */
    OnCover,

    /** Dark grey, on a black background. */
    Tonal,

    /** The icon alone. */
    Bare,

    /** Accent: a state that is on. */
    Active,

    /** Something went wrong. */
    Problem,
}

/**
 * Round icon button of the round screens (DEC-022).
 *
 * @param selected for a button that is on or off, or one choice among several: read by TalkBack.
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
    style: RoundButtonStyle = RoundButtonStyle.OnCover,
    enabled: Boolean = true,
    selected: Boolean? = null,
    role: Role = Role.Button,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val container = when (style) {
        RoundButtonStyle.Main -> Color.White
        RoundButtonStyle.OnCover -> Color.Black.copy(alpha = 0.55f)
        RoundButtonStyle.Tonal -> MaterialTheme.colorScheme.surfaceContainerHigh
        RoundButtonStyle.Bare -> Color.Transparent
        RoundButtonStyle.Active -> MaterialTheme.colorScheme.primary
        RoundButtonStyle.Problem -> MaterialTheme.colorScheme.error
    }
    val content = when (style) {
        RoundButtonStyle.Main,
        RoundButtonStyle.Active,
        RoundButtonStyle.Problem,
        -> Color.Black

        else -> Color.White
    }
    Box(
        modifier = modifier
            .size(size)
            .alpha(
                when {
                    !enabled -> 0.4f
                    pressed -> 0.7f
                    else -> 1f
                },
            )
            .clip(CircleShape)
            .background(container)
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = content,
            modifier = Modifier.size(size * if (style == RoundButtonStyle.Main) 0.6f else 0.5f),
        )
    }
}
