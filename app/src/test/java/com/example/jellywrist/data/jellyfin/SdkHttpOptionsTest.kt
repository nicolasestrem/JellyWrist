package com.example.jellywrist.data.jellyfin

import com.example.jellywrist.data.net.PinRegistry
import com.example.jellywrist.di.NetworkModule
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class SdkHttpOptionsTest {

    /**
     * The SDK replaces the limits of the client it is given. With its defaults, an answer that needed
     * more than 30 s over a slow watch link was shown as "Cannot reach server".
     */
    @Test
    fun `a slow answer gets time and an absent server is still reported quickly`() {
        val sharedClient = NetworkModule.provideOkHttpClient(PinRegistry())

        val sdkClient = OkHttpFactory(base = sharedClient).createClient(SDK_HTTP_OPTIONS)

        assertEquals(120_000, sdkClient.callTimeoutMillis)
        assertEquals(60_000, sdkClient.readTimeoutMillis)
        assertEquals(6_000, sdkClient.connectTimeoutMillis)
    }
}
