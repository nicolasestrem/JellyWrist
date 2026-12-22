package com.example.jellywrist.data.net

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * End-to-end TLS tests for [CertificateFetcher] (abort-on-observe probe handshake) and
 * [PinningTrustManager] + [OkHttpClient] integration (DEC-006).
 */
class CertificateFetcherTest {

    private lateinit var server: MockWebServer
    private lateinit var serverCertificate: X509Certificate
    private lateinit var expectedSha256: String

    @Before
    fun setUp() {
        val ksBytes = Base64.getDecoder().decode(SYNTHETIC_PKCS12_BASE64.replace("\\s".toRegex(), ""))
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(ByteArrayInputStream(ksBytes), KEYSTORE_PASSWORD)
        }
        serverCertificate = keyStore.getCertificate("test") as X509Certificate
        expectedSha256 = PinningTrustManager.sha256Hex(serverCertificate)

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, KEYSTORE_PASSWORD)
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, null)
        }

        server = MockWebServer()
        server.useHttps(sslContext.socketFactory, false)
        server.start()
    }

    @After
    fun tearDown() {
        if (::server.isInitialized) {
            server.shutdown()
        }
    }

    @Test
    fun `CertificateFetcher captures SHA-256 fingerprint and aborts probe handshake without HTTP exchange`() = runTest {
        val fetcher = CertificateFetcher()
        val httpsUrl = "https://localhost:${server.port}"

        val result = fetcher.fetch(httpsUrl)

        assertTrue("Expected successful certificate capture, got $result", result.isSuccess)
        val presented = result.getOrThrow()
        assertEquals(expectedSha256, presented.sha256Hex)
        assertTrue(presented.subject.contains("CN=jellyfin.example.com"))
        assertEquals(serverCertificate.notAfter.time, presented.notAfterEpochMs)
        assertEquals("No HTTP request may be sent over the probe socket", 0, server.requestCount)
    }

    @Test
    fun `CertificateFetcher rejects plain HTTP URLs`() = runTest {
        val result = CertificateFetcher().fetch("http://localhost:8096")
        assertTrue(result.isFailure)
    }

    @Test
    fun `CertificateFetcher propagates transport failure when no certificate is presented`() = runTest {
        val closedPort = java.net.ServerSocket(0).use { it.localPort }
        val result = CertificateFetcher().fetch("https://localhost:$closedPort")
        assertTrue(result.isFailure)
    }

    @Test
    fun `OkHttpClient with PinningTrustManager rejects unpinned self-signed and accepts matching pin`() {
        val pinRegistry = PinRegistry()
        val trustManager = PinningTrustManager.create { pinRegistry.pins }
        val client = OkHttpClient.Builder()
            .dns { listOf(InetAddress.getByName(server.hostName)) }
            .sslSocketFactory(trustManager.sslContext().socketFactory, trustManager)
            .build()
        val httpsUrl = "https://localhost:${server.port}/System/Info/Public"

        // 1. Unpinned self-signed certificate fails TLS handshake.
        try {
            client.newCall(Request.Builder().url(httpsUrl).build()).execute().close()
            fail("Unpinned self-signed server must fail TLS handshake")
        } catch (_: SSLHandshakeException) {
            // expected
        }

        // 2. Pinning the exact SHA-256 fingerprint allows HTTPS requests to localhost (in SAN).
        pinRegistry.update(expectedSha256)
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        client.newCall(Request.Builder().url(httpsUrl).build()).execute().use { resp ->
            assertEquals(200, resp.code)
            assertEquals("ok", resp.body.string())
        }
    }

    @Test
    fun `OkHttpClient still enforces HostnameVerifier even when certificate fingerprint is pinned`() {
        val trustManager = PinningTrustManager.create { setOf(expectedSha256) }
        // Route `wrong-host.example.com` to the local MockWebServer IP so TLS connects,
        // then verify OkHttp's default HostnameVerifier rejects the mismatched hostname.
        val client = OkHttpClient.Builder()
            .dns { listOf(InetAddress.getByName(server.hostName)) }
            .sslSocketFactory(trustManager.sslContext().socketFactory, trustManager)
            .build()

        try {
            client.newCall(
                Request.Builder().url("https://wrong-host.example.com:${server.port}/").build(),
            ).execute().close()
            fail("Mismatched hostname must be rejected by OkHttp HostnameVerifier even when pinned")
        } catch (_: SSLPeerUnverifiedException) {
            // expected: DEC-006 defense-in-depth
        }
    }

    private companion object {
        val KEYSTORE_PASSWORD = "testpass".toCharArray()

        // Synthetic self-signed test PKCS12 fixture (CN=jellyfin.example.com, SAN=localhost,127.0.0.1).
        const val SYNTHETIC_PKCS12_BASE64 = """
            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
        """
    }
}
