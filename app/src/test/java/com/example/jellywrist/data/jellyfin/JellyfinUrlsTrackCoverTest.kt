package com.example.jellywrist.data.jellyfin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The player and Home show this cover on the whole screen. */
class JellyfinUrlsTrackCoverTest {

    private fun cover(albumId: String?, imageTag: String?) = JellyfinUrls.trackCover(
        baseUrl = "https://music.example.com/",
        trackId = "track",
        albumId = albumId,
        imageTag = imageTag,
    )

    @Test
    fun `a track without its own image shows the album cover`() {
        assertEquals(
            "https://music.example.com/Items/album/Images/Primary?fillWidth=480",
            cover(albumId = "album", imageTag = null),
        )
    }

    @Test
    fun `a tag is kept so that a new cover replaces the cached one`() {
        assertEquals(
            "https://music.example.com/Items/album/Images/Primary?fillWidth=480&tag=v1",
            cover(albumId = "album", imageTag = "v1"),
        )
    }

    @Test
    fun `a single without album uses its own image`() {
        assertEquals(
            "https://music.example.com/Items/track/Images/Primary?fillWidth=480&tag=v1",
            cover(albumId = null, imageTag = "v1"),
        )
    }

    @Test
    fun `no image is requested when neither the track nor an album can have one`() {
        assertNull(cover(albumId = null, imageTag = null))
    }
}
