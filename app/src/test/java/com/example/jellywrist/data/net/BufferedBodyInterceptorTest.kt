package com.example.jellywrist.data.net

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * The SDK reads the body on its caller's thread, often the main one: every byte must
 * already be in memory when the response is handed over.
 */
class BufferedBodyInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `the whole body is in memory when the caller receives the response`() {
        val body = "x".repeat(BODY_SIZE)
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(body))

        fetch().use { response ->
            assertEquals(BODY_SIZE.toLong(), response.body.source().buffer.size)
            assertEquals("application", response.body.contentType()?.type)
            assertEquals(body, response.body.string())
        }
    }

    @Test
    fun `an error status passes through unchanged`() {
        server.enqueue(MockResponse().setResponseCode(401))

        fetch().use { assertEquals(401, it.code) }
    }

    private fun fetch(): Response {
        val client = OkHttpClient.Builder().addInterceptor(BufferedBodyInterceptor).build()
        val result = CompletableFuture<Response>()
        client.newCall(Request.Builder().url(server.url("/")).build()).enqueue(
            object : Callback {
                override fun onResponse(call: Call, response: Response) {
                    result.complete(response)
                }

                override fun onFailure(call: Call, e: IOException) {
                    result.completeExceptionally(e)
                }
            },
        )
        return result.get(10, TimeUnit.SECONDS)
    }

    private companion object {
        /** Far larger than one OkHttp read, so an unbuffered body could not pass by luck. */
        const val BODY_SIZE = 1_000_000
    }
}
