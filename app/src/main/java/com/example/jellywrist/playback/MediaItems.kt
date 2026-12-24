package com.example.jellywrist.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.jellyfin.JellyfinUrls

/**
 * Conversion [TrackEntity] → [MediaItem] (PLAN.md §8 task 9).
 *
 * **Only `READY` tracks are convertible**: the playback source is cache-only
 * (no streaming in v1, PLAN.md §1.2) and any playback of a non-downloaded track would
 * fail by construction. [playableQueue] applies this filter — it is the sole
 * playback-queue factory in the app.
 *
 * `customCacheKey = trackId` must be identical to the key used at download time
 * ([com.example.jellywrist.download.DownloadEnqueuer]): it is what addresses the bytes
 * in the shared `SimpleCache`, independently of the URL.
 */
object MediaItems {

    /** Metadata extra carrying the originating collection ID for [QueueStore] and [com.example.jellywrist.tile.JellyTile]. */
    const val EXTRA_COLLECTION_ID = "jellywrist_collection_id"

    /**
     * Pure filter: playable tracks (`READY`), order preserved. Separated from [MediaItem]
     * construction (which touches `android.net.Uri`, not runnable in JVM tests) to stay
     * unit-testable (REQ-011).
     */
    fun playableTracks(tracks: List<TrackEntity>): List<TrackEntity> =
        tracks.filter { it.state == TrackState.READY }

    /** Playable playback queue: filters to `READY` tracks, order preserved. */
    fun playableQueue(
        tracks: List<TrackEntity>,
        baseUrl: String,
        collectionId: String? = null,
    ): List<MediaItem> = playableTracks(tracks).map { toMediaItem(it, baseUrl, collectionId) }

    /** Converts a `READY` track. The caller guarantees the state — see [playableQueue]. */
    fun toMediaItem(
        track: TrackEntity,
        baseUrl: String,
        collectionId: String? = null,
    ): MediaItem {
        val artworkUri = track.imageTag?.let {
            // Home and the player show the cover on the whole screen (DEC-022).
            JellyfinUrls.primaryImage(
                baseUrl = baseUrl,
                itemId = track.albumId ?: track.id,
                tag = it,
                fillWidth = JellyfinUrls.FULL_SCREEN_COVER_WIDTH,
            ).toUri()
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(artworkUri)
            .setTrackNumber(track.indexNumber)
        if (collectionId != null) {
            metadataBuilder.setExtras(
                Bundle().apply { putString(EXTRA_COLLECTION_ID, collectionId) },
            )
        }
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(JellyfinUrls.trackFile(baseUrl, track.id).toUri())
            .setCustomCacheKey(track.id)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}
