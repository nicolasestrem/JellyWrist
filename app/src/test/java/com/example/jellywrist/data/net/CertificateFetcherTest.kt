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
        server.shutdown()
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
    fun `OkHttpClient with PinningTrustManager rejects unpinned self-signed and accepts matching pin`() {
        val pinRegistry = PinRegistry()
        val trustManager = PinningTrustManager.create { pinRegistry.pins }
        val client = OkHttpClient.Builder()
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
