package com.example.jellywrist.di

import com.example.jellywrist.data.net.PinRegistry
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkModuleTest {

    /** A redirect must not change the protocol the user saw and accepted (DEC-020). */
    @Test
    fun `a redirect to the other protocol is not followed`() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setResponseCode(301)
                    .setHeader("Location", server.url("/").toString().replace("http://", "https://")),
            )
            val client: OkHttpClient = NetworkModule.provideOkHttpClient(PinRegistry())

            client.newCall(Request.Builder().url(server.url("/")).build()).execute().use { response ->
                assertEquals(301, response.code)
            }
        } finally {
            server.shutdown()
        }
    }
}
