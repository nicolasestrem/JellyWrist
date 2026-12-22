package com.example.jellywrist.ui.components

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.jellywrist.R
import com.example.jellywrist.ui.theme.JellyWristTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * GAP-019 regression coverage: [NowPlayingPill] navigates to the Player, so its accessible
 * action must be described by the localized open-player label and must never advertise
 * Play/Pause (the leading glyph is decorative).
 */
@RunWith(AndroidJUnit4::class)
class NowPlayingPillUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun playingPill_describesOpenPlayerAction_notPlayPause() {
        var clicks = 0
        val openPlayerLabel = context.getString(R.string.hub_player_subtitle)

        composeRule.setContent {
            JellyWristTheme {
                NowPlayingPill(title = "Midnight Signal", isPlaying = true, onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithContentDescription(openPlayerLabel)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, clicks)

        composeRule.onNodeWithContentDescription(context.getString(R.string.player_play))
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_pause))
            .assertDoesNotExist()
    }

    @Test
    fun idlePillWithoutTitle_stillDescribesOpenPlayerAction() {
        val openPlayerLabel = context.getString(R.string.hub_player_subtitle)

        composeRule.setContent {
            JellyWristTheme {
                NowPlayingPill(title = null, isPlaying = false, onClick = {})
            }
        }

        composeRule.onNodeWithContentDescription(openPlayerLabel).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.player_unknown_title))
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_play))
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_pause))
            .assertDoesNotExist()
    }
}
