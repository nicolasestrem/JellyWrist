package com.example.jellywrist.data.net

import androidx.media3.common.C
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException

/**
 * JVM tests for [JellyDataSource] HTTP Range resume and error handling (REQ-003 / DEC-003).
 */
class JellyDataSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `full download sends no Range header and reads complete body`() {
        val payload = "0123456789abcdef".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(payload)),
        )
        val source = JellyDataSource(client) { mapOf("Authorization" to "MediaBrowser Token=\"t1\"") }
        val url = server.url("/Items/track-1/File").toString()

        val length = source.openForTest(url = url)
        val received = readAll(source)
        source.close()

        assertEquals(payload.size.toLong(), length)
        assertArrayEquals(payload, received)
        val recorded = server.takeRequest()
        assertNull(recorded.getHeader("Range"))
        assertEquals("MediaBrowser Token=\"t1\"", recorded.getHeader("Authorization"))
    }

    @Test
    fun `open-ended Range resume sends bytes offset header and accepts HTTP 206`() {
        val tail = "56789abcdef".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 5-15/16")
                .setBody(Buffer().write(tail)),
        )
        val source = JellyDataSource(client) { emptyMap() }
        val url = server.url("/Items/track-1/File").toString()

        val length = source.openForTest(url = url, position = 5L)
        val received = readAll(source)
        source.close()

        assertEquals(tail.size.toLong(), length)
        assertArrayEquals(tail, received)
        val recorded = server.takeRequest()
        assertEquals("bytes=5-", recorded.getHeader("Range"))
    }

    @Test
    fun `bounded Range request formats inclusive end byte`() {
        val slice = "56789".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 5-9/16")
                .setBody(Buffer().write(slice)),
        )
        val source = JellyDataSource(client) { emptyMap() }
        val url = server.url("/Items/track-1/File").toString()

        val length = source.openForTest(url = url, position = 5L, length = 5L)
        val received = readAll(source)
        source.close()

        assertEquals(5L, length)
        assertArrayEquals(slice, received)
        val recorded = server.takeRequest()
        assertEquals("bytes=5-9", recorded.getHeader("Range"))
    }

    @Test
    fun `HTTP 200 on a Range request is rejected to prevent silent file corruption`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("0123456789abcdef"),
        )
        val source = JellyDataSource(client) { emptyMap() }
        val url = server.url("/Items/track-1/File").toString()

        try {
            source.openForTest(url = url, position = 5L)
            fail("HTTP 200 in response to a Range request must throw IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("Server ignored Range"))
        }
    }

    @Test
    fun `truncated response throws EOFException before marking complete`() {
        val source = JellyDataSource(client) { emptyMap() }
        val url = server.url("/Items/track-1/File").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setBody("short"),
        )

        // Request 10 bytes starting at offset 0, while the server only delivers 5 bytes.
        source.openForTest(url = url, position = 0L, length = 10L)
        try {
            readAll(source)
            fail("Truncated body must throw EOFException")
        } catch (e: EOFException) {
            assertTrue(e.message.orEmpty().contains("Truncated response"))
        } finally {
            source.close()
        }
    }

    @Test
    fun `headerProvider is re-evaluated on every open so refreshed tokens apply`() {
        var token = "first-token"
        val source = JellyDataSource(client) { mapOf("Authorization" to token) }
        val url = server.url("/Items/track-1/File").toString()

        server.enqueue(MockResponse().setResponseCode(200).setBody("abc"))
        source.openForTest(url = url)
        readAll(source)
        source.close()

        token = "second-token"
        server.enqueue(MockResponse().setResponseCode(200).setBody("def"))
        source.openForTest(url = url)
        readAll(source)
        source.close()

        assertEquals("first-token", server.takeRequest().getHeader("Authorization"))
        assertEquals("second-token", server.takeRequest().getHeader("Authorization"))
    }

    private fun readAll(source: JellyDataSource): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8)
        while (true) {
            val n = source.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
