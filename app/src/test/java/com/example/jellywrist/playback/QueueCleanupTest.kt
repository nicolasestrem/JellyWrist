package com.example.jellywrist.playback

import com.example.jellywrist.data.db.PlayableTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueCleanupTest {

    private val kept = PlayableTrack("a", kept = true)
    private val notKept = PlayableTrack("a", kept = false)

    private fun saved(ids: List<String>, index: Int) =
        SavedQueue(trackIds = ids, index = index, positionMs = 42_000L, lastCollectionId = null)

    @Test
    fun `a track the user stops keeping leaves the queue before its bytes are deleted`() {
        assertEquals(setOf("a"), QueueCleanup.removedTracks(listOf(kept), listOf(notKept)))
    }

    @Test
    fun `a track whose bytes are deleted leaves the queue`() {
        assertEquals(setOf("a"), QueueCleanup.removedTracks(listOf(kept), emptyList()))
        assertEquals(setOf("a"), QueueCleanup.removedTracks(listOf(notKept), emptyList()))
    }

    @Test
    fun `other changes leave the queue alone`() {
        val other = PlayableTrack("b", kept = true)
        assertEquals(emptySet<String>(), QueueCleanup.removedTracks(listOf(kept), listOf(kept, other)))
        assertEquals(emptySet<String>(), QueueCleanup.removedTracks(listOf(notKept), listOf(notKept, other)))
        assertEquals(emptySet<String>(), QueueCleanup.removedTracks(listOf(notKept), listOf(kept)))
    }

    @Test
    fun `playback resumes on the saved track when earlier ones are gone`() {
        val point = QueueCleanup.resumePoint(saved(listOf("a", "b", "c"), index = 2), listOf("b", "c"))
        assertEquals(ResumePoint(1, 42_000L), point)
    }

    @Test
    fun `playback resumes at the start of the next track when the saved one is gone`() {
        val point = QueueCleanup.resumePoint(saved(listOf("a", "b", "c"), index = 1), listOf("a", "c"))
        assertEquals(ResumePoint(1, 0L), point)
    }

    @Test
    fun `playback resumes at the top when nothing followed the saved track`() {
        val point = QueueCleanup.resumePoint(saved(listOf("a", "b"), index = 1), listOf("a"))
        assertEquals(ResumePoint(0, 0L), point)
    }
}
