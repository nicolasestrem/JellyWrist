package com.example.jellywrist.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** Identity of a certificate presented by a server, shown to the user before pinning. */
data class PresentedCertificate(
    val sha256Hex: String,
    val subject: String,
    val issuer: String,
    val notAfterEpochMs: Long,
)

/**
 * Aborts the probe TLS handshake immediately once the server's certificate chain has been
 * observed, ensuring [CertificateFetcher]'s [X509TrustManager] **never** accepts a connection
 * or returns normally (DEC-006; avoids Google Play's `UnsafeTrustManager` anti-pattern).
 */
private class CertificateObservedException :
    CertificateException("Server certificate chain captured; aborting probe handshake")

/**
 * Retrieves the leaf certificate presented by a server, **without ever trusting
 * it** (PLAN.md §3.1: the user sees the fingerprint and decides).
 *
 * The probe [X509TrustManager] unconditionally throws [CertificateException]: it records
 * the presented chain during `ServerHello` and immediately aborts the TLS handshake before
 * any session completes or application byte is exchanged. Recording the chain prior to
 * throwing also avoids relying on Android Conscrypt's JNI exception cause wrapping.
 * Confined to this single probe socket — never installed on an HTTP client (DEC-006).
 */
@Singleton
class CertificateFetcher @Inject constructor() {

    suspend fun fetch(baseUrl: String): Result<PresentedCertificate> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = URI(baseUrl)
            require(uri.scheme == "https") { "Pinning only applies to HTTPS" }
            val host = uri.host ?: error("Missing host in $baseUrl")
            val port = uri.port.takeIf { it > 0 } ?: DEFAULT_HTTPS_PORT

            var observedChain: Array<X509Certificate>? = null
            val observer = object : X509TrustManager {
                override fun checkClientTrusted(
                    chain: Array<out X509Certificate>,
                    authType: String,
                ) {
                    throw CertificateException("Client certificates are not supported")
                }

                override fun checkServerTrusted(
                    chain: Array<out X509Certificate>,
                    authType: String,
                ) {
                    observedChain = Array(chain.size) { index -> chain[index] }
                    throw CertificateObservedException()
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }

            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf(observer), null)
            var handshakeCompletedNormally = false
            try {
                (ctx.socketFactory.createSocket(host, port) as SSLSocket).use { socket ->
                    socket.soTimeout = HANDSHAKE_TIMEOUT_MS
                    socket.startHandshake()
                    handshakeCompletedNormally = true
                }
            } catch (e: Exception) {
                // If no server certificate was observed before the failure (e.g. connect
                // refusal, timeout, or non-TLS endpoint), surface the underlying transport error.
                if (observedChain == null) throw e
            }
            check(!handshakeCompletedNormally) { "Probe handshake unexpectedly succeeded without throwing" }

            val leaf = observedChain?.firstOrNull() ?: error("No certificate presented")
            PresentedCertificate(
                sha256Hex = PinningTrustManager.sha256Hex(leaf),
                subject = leaf.subjectX500Principal.name,
                issuer = leaf.issuerX500Principal.name,
                notAfterEpochMs = leaf.notAfter.time,
            )
        }
    }

    private companion object {
        const val DEFAULT_HTTPS_PORT = 443
        const val HANDSHAKE_TIMEOUT_MS = 10_000
    }
}
