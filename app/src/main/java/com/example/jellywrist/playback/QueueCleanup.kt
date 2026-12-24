package com.example.jellywrist.playback

import com.example.jellywrist.data.db.PlayableTrack

/**
 * Rules that keep the playback queue in step with the music on the watch. Pure functions: the
 * player side lives in [JellyPlaybackService].
 */
object QueueCleanup {

    /**
     * Tracks to take out of the queue between two states of the database: those whose bytes were
     * deleted, and those the user just stopped keeping.
     *
     * The second case matters because deleting the bytes waits for the next sync pass, which can
     * be hours away. Only the *change* counts: a track that was already not kept stays playable
     * until its bytes are deleted.
     */
    fun removedTracks(before: List<PlayableTrack>, after: List<PlayableTrack>): Set<String> {
        val keptAfter = after.associate { it.id to it.kept }
        return before
            .filter { track ->
                val kept = keptAfter[track.id]
                kept == null || (track.kept && !kept)
            }
            .mapTo(mutableSetOf()) { it.id }
    }

    /**
     * Where to resume [saved] once only [playableIds] are left of it, in order.
     *
     * The saved position belongs to one track: if that track is gone, playback resumes at the
     * start of the one that followed it.
     */
    fun resumePoint(saved: SavedQueue, playableIds: List<String>): ResumePoint {
        val current = saved.trackIds.getOrNull(saved.index)
        val index = playableIds.indexOf(current)
        if (index >= 0) return ResumePoint(index, saved.positionMs)
        val playable = playableIds.toSet()
        val next = saved.trackIds.take(saved.index).count { it in playable }
        return ResumePoint(if (next < playableIds.size) next else 0, 0L)
    }
}

data class ResumePoint(val index: Int, val positionMs: Long)
