package com.example.jellywrist.mobile.ui.screens.home

import androidx.annotation.StringRes
import com.example.jellywrist.mobile.R
import com.example.jellywrist.wire.WireLocalCollectionIds

/**
 * Localized display label for a pinned collection received from the watch.
 *
 * Watch-local collections (the random mix) are stored on the watch with a fixed English
 * placeholder name that travels verbatim in the wire's `name` field. Like the watch UI,
 * the phone matches on the stable wire id and substitutes its own localized label; any
 * other id is a server collection whose name is already the user's own data.
 *
 * Returns the string resource to display, or `null` to fall back to the wire name.
 */
@StringRes
fun pinnedCollectionNameRes(collectionId: String): Int? =
    if (collectionId == WireLocalCollectionIds.LOCAL_RANDOM_MIX) {
        R.string.random_mix_title
    } else {
        null
    }
