package com.example.jellywrist.download

import android.content.Context
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides whether starting [JellyDownloadService] is safe in the current process.
 *
 * Around a watch restart, Android wakes the app to deliver `BOOT_COMPLETED` (WorkManager
 * declares a receiver for it) and briefly lets it start foreground services. Since Android 15
 * that permission excludes the `dataSync` type, but the refusal only comes later: the start
 * call succeeds, then `startForeground` throws `ForegroundServiceStartNotAllowedException`
 * inside Media3's `DownloadService`, which crashes the app. No caller can catch it.
 *
 * So the service is only started where that permission is not what lets it through: once the
 * app has been on screen in this process, or when the user exempted it from battery limits.
 * This only guards the restart case: later background starts still go through, and Android
 * refuses them itself with an exception the callers catch (GAP-014). Refused work stays in the
 * download index, and [DownloadResumer] starts it when the app is opened.
 */
@Singleton
class ForegroundStartGate internal constructor(
    private val hasBatteryExemption: () -> Boolean,
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        hasBatteryExemption = {
            context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
        },
    )

    @Volatile private var uiWasVisible = false

    /** Called whenever the activity becomes visible. */
    fun onUiVisible() {
        uiWasVisible = true
    }

    fun allowsStart(): Boolean = uiWasVisible || hasBatteryExemption()
}
