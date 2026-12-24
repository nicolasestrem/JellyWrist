package com.example.jellywrist.download

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.media3.exoplayer.offline.Download
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.example.jellywrist.R

/**
 * Wear OS Ongoing Activity for downloads (quality guideline WO-V4, DEC-020): the tappable
 * watch face icon and the launcher's Recents entry that lead back to the sync screen.
 *
 * Playback needs no equivalent: Wear OS derives it from the Media3 media notification and
 * the session's `sessionActivity`. Publishing one there too would duplicate it.
 */
internal object DownloadOngoingActivity {

    /** Only while bytes are (about to be) moving: not when paused, not when only deleting. */
    fun isActive(states: List<Int>, notMetRequirements: Int): Boolean =
        notMetRequirements == 0 && states.any {
            it == Download.STATE_DOWNLOADING || it == Download.STATE_QUEUED || it == Download.STATE_RESTARTING
        }

    /** Returns [notification] carrying the Ongoing Activity that opens [touchIntent]. */
    fun attach(
        context: Context,
        notificationId: Int,
        notification: Notification,
        touchIntent: PendingIntent,
    ): Notification {
        // Media3's helper only hands out a built notification; this recovers its builder.
        val builder = NotificationCompat.Builder(context, notification)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        OngoingActivity.Builder(context, notificationId, builder)
            .setStaticIcon(R.drawable.ic_launcher_monochrome)
            .setTouchIntent(touchIntent)
            .setStatus(
                Status.Builder()
                    .addTemplate(context.getString(R.string.downloads_ongoing_status))
                    .build(),
            )
            .build()
            .apply(context)
        return builder.build()
    }
}
