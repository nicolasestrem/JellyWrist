package com.example.jellywrist.mobile.ui.screens.home

import com.example.jellywrist.mobile.R
import com.example.jellywrist.wire.WireLocalCollectionIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The random mix is pinned on the watch under a stable id with a fixed English placeholder
 * name on the wire; the phone must match on the id — exactly, with no tolerance that could
 * swallow a real server collection — and fall back to the wire name for everything else.
 */
class PinnedCollectionLabelTest {

    @Test
    fun `local random mix maps to the localized title`() {
        assertEquals(
            R.string.random_mix_title,
            pinnedCollectionNameRes(WireLocalCollectionIds.LOCAL_RANDOM_MIX),
        )
    }

    @Test
    fun `server collections keep their wire name`() {
        assertNull(pinnedCollectionNameRes("0ea8b4a3c7d24e1f9b6a5d3e2c1f0a4b"))
        assertNull(pinnedCollectionNameRes("d4f1e2c3-b5a6-4789-9012-3456789abcde"))
        assertNull(pinnedCollectionNameRes(""))
    }

    @Test
    fun `id matching is exact, not a prefix, suffix, padded or case-insensitive match`() {
        assertNull(pinnedCollectionNameRes("local-random-songsx"))
        assertNull(pinnedCollectionNameRes("xlocal-random-songs"))
        assertNull(pinnedCollectionNameRes("local-random-song"))
        assertNull(pinnedCollectionNameRes("local-random-songs "))
        assertNull(pinnedCollectionNameRes(" local-random-songs"))
        assertNull(pinnedCollectionNameRes("LOCAL-RANDOM-SONGS"))
        assertNull(pinnedCollectionNameRes("Local-Random-Songs"))
    }
}
