package com.example.jellywrist.tile

import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test

class JellyTileTest {

    @Test
    fun `MAIN_ACTIVITY_CLASS matches actual MainActivity binary class name`() {
        assertEquals(MainActivity::class.java.name, JellyTile.MAIN_ACTIVITY_CLASS)
    }

    @Test
    fun `resolveTileSubtitle returns emptyLabel when no collections are pinned`() {
        val result = JellyTile.resolveTileSubtitle(
            lastCollectionId = "c1",
            pinnedCollections = emptyList(),
            randomMixLabel = "Random Mix",
            emptyLabel = "No synced collection",
        )
        assertEquals("No synced collection", result)
    }

    @Test
    fun `resolveTileSubtitle prefers active playback collection over newer synced collection`() {
        val pinned = listOf(
            CollectionEntity(
                id = "c1",
                type = CollectionType.PLAYLIST,
                name = "Morning Run",
                pinned = true,
                lastSyncAtEpochMs = 1_000L,
            ),
            CollectionEntity(
                id = "c2",
                type = CollectionType.ALBUM,
                name = "Night Drive",
                pinned = true,
                lastSyncAtEpochMs = 5_000L,
            ),
        )
        val result = JellyTile.resolveTileSubtitle(
            lastCollectionId = "c1",
            pinnedCollections = pinned,
            randomMixLabel = "Random Mix",
            emptyLabel = "No synced collection",
        )
        assertEquals("Morning Run", result)
    }

    @Test
    fun `resolveTileSubtitle localizes local-only random mix collection`() {
        val pinned = listOf(
            CollectionEntity(
                id = "local-random-songs",
                type = CollectionType.PLAYLIST,
                name = "Random mix (100)",
                pinned = true,
                localOnly = true,
                lastSyncAtEpochMs = 2_000L,
            ),
        )
        val result = JellyTile.resolveTileSubtitle(
            lastCollectionId = null,
            pinnedCollections = pinned,
            randomMixLabel = "Mix aléatoire",
            emptyLabel = "Aucune collection synchronisée",
        )
        assertEquals("Mix aléatoire", result)
    }

    @Test
    fun `signed-out tile asks to sign in even if a collection label is available`() {
        assertEquals(TileContent.SignIn, JellyTile.resolveTileContent(signedIn = false, subtitle = "Morning Run"))
    }

    @Test
    fun `signed-in tile offers to resume the resolved collection`() {
        assertEquals(
            TileContent.Resume("Morning Run"),
            JellyTile.resolveTileContent(signedIn = true, subtitle = "Morning Run"),
        )
    }
}
