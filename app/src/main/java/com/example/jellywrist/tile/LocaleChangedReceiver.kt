package com.example.jellywrist.tile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.wear.tiles.TileService

/**
 * Redraws the tile when the watch language changes. The system keeps showing the last tile it
 * received, so its text would otherwise stay in the old language until the hourly refresh.
 *
 * Declared in the manifest because the app is usually not running at that moment.
 */
class LocaleChangedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_LOCALE_CHANGED) return
        // Application context: a receiver's own context is not allowed to bind to services.
        TileService.getUpdater(context.applicationContext).requestUpdate(JellyTile::class.java)
    }
}
