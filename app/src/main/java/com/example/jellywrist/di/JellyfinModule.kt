package com.example.jellywrist.di

import android.content.Context
import com.example.jellywrist.BuildConfig
import com.example.jellywrist.data.jellyfin.JellyfinBackend
import com.example.jellywrist.data.jellyfin.JellyfinBackendImpl
import com.example.jellywrist.data.net.BufferedBodyInterceptor
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.android.androidDevice
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import javax.inject.Singleton

/**
 * Hilt module for the Jellyfin layer.
 *
 * Provides the singleton [Jellyfin] SDK instance (OkHttp backend) and binds the
 * [JellyfinBackend] port to its [JellyfinBackendImpl] implementation. The SDK then exposes
 * `jellyfin.discovery` (UDP 7359 discovery) and `jellyfin.createApi(baseUrl)` (typed HTTP
 * client). [com.example.jellywrist.data.repo.ServerRepository] is built via constructor
 * injection.
 *
 * See PLAN.md §3.1 (server connection) and §11 (`di/` + `data/jellyfin/` layout).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class JellyfinModule {

    @Binds
    @Singleton
    abstract fun bindJellyfinBackend(impl: JellyfinBackendImpl): JellyfinBackend

    companion object {
        private const val SPEED_BUILD_TYPE = "speed"

        /**
         * The SDK instance is built on the **shared OkHttp client**: JSON calls thus
         * benefit from the same TLS policy (opt-in pinning, DEC-006) as Media3 downloads
         * and Coil cover art — two divergent policies would leave pinning ineffective on
         * half the traffic.
         */
        @Provides
        @Singleton
        fun provideJellyfin(
            @ApplicationContext appContext: Context,
            okHttpClient: okhttp3.OkHttpClient,
        ): Jellyfin = createJellyfin {
            // `context` is required with the Android variant of the SDK (jellyfin-android).
            context = appContext
            clientInfo = ClientInfo("JellyWrist", BuildConfig.VERSION_NAME)
            // The derived client keeps the shared connection pool and TLS policy.
            apiClientFactory = org.jellyfin.sdk.api.okhttp.OkHttpFactory(
                base = okHttpClient.newBuilder()
                    .addInterceptor(BufferedBodyInterceptor)
                    .build(),
            )
            deviceInfo = androidDevice(appContext).let { device ->
                if (BuildConfig.BUILD_TYPE == SPEED_BUILD_TYPE) {
                    // ANDROID_ID is the same for two apps signed with the same key, and the server
                    // drops a user's earlier token when they sign in again from the same device ID:
                    // signing in to the speed build would sign the everyday app out.
                    DeviceInfo(id = "${device.id}-speed", name = "${device.name} (speed test)")
                } else {
                    device
                }
            }
        }
    }
}
