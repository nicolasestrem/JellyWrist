package com.example.jellywrist.download

import com.example.jellywrist.data.db.TrackState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single authoritative codec compatibility source (DEC-003 / DEC-004).
 *
 * Shared by [com.example.jellywrist.sync.diff] (pre-download flagging) and
 * [Media3TrackDownloader] (post-download final state). Codecs **not decodable** by ExoPlayer
 * are still downloaded (DEC-003: keep original file), but their final state is
 * [TrackState.UNSUPPORTED] rather than [TrackState.READY].
 */
@Singleton
class CodecSupport @Inject constructor() {

    /**
     * Determines the final state of a track once downloaded, based on its codec.
     *
     * If the codec is `null`/blank (missing metadata) or in [DECODABLE_CODECS], returns
     * [TrackState.READY]. Otherwise returns [TrackState.UNSUPPORTED].
     */
    fun finalStateForCodec(codec: String?): TrackState =
        if (isDecodable(codec)) TrackState.READY else TrackState.UNSUPPORTED

    companion object {
        /**
         * Codecs decodable by ExoPlayer on Wear OS (FLAC, MP3, AAC, Vorbis, Opus, WAV, PCM,
         * plus common AAC container aliases reported in Jellyfin's codec metadata).
         */
        val DECODABLE_CODECS: Set<String> = setOf(
            "flac",
            "mp3",
            "aac",
            "m4a",
            "vorbis",
            "opus",
            "wav",
            "pcm",
            "m4a(aac)",
            "mp4(aac)",
        )

        /**
         * Returns `true` when [codec] is missing/blank (optimistic fallback when Jellyfin
         * omits stream metadata) or matches [DECODABLE_CODECS] case-insensitively.
         */
        fun isDecodable(codec: String?): Boolean =
            codec.isNullOrBlank() || codec.trim().lowercase() in DECODABLE_CODECS
    }
}
