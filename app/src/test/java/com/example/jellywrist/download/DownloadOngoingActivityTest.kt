package com.example.jellywrist.download

import androidx.media3.exoplayer.offline.Download
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the watch face indicator is shown for downloads (Wear OS quality WO-V4, DEC-020). */
class DownloadOngoingActivityTest {

    @Test
    fun `shown while a track is downloading`() {
        assertTrue(
            DownloadOngoingActivity.isActive(
                states = listOf(Download.STATE_QUEUED, Download.STATE_DOWNLOADING),
                notMetRequirements = 0,
            ),
        )
    }

    @Test
    fun `shown while tracks are only queued between two downloads`() {
        assertTrue(DownloadOngoingActivity.isActive(listOf(Download.STATE_QUEUED), notMetRequirements = 0))
    }

    @Test
    fun `hidden while paused for unmet conditions`() {
        assertFalse(DownloadOngoingActivity.isActive(listOf(Download.STATE_QUEUED), notMetRequirements = 1))
    }

    @Test
    fun `hidden when the service only removes files`() {
        assertFalse(DownloadOngoingActivity.isActive(listOf(Download.STATE_REMOVING), notMetRequirements = 0))
    }

    @Test
    fun `hidden without any download`() {
        assertFalse(DownloadOngoingActivity.isActive(emptyList(), notMetRequirements = 0))
    }
}
