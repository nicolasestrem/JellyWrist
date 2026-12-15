package com.example.jellywrist.ui.error

import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException

class ErrorMapperTest {

    @Test
    fun `CancellationException is always rethrown regardless of connectivity`() {
        for (connected in listOf(true, false)) {
            try {
                ErrorMapper.map(CancellationException("cancelled"), isNetworkConnected = connected)
                fail("Expected CancellationException to be rethrown when isNetworkConnected=$connected")
            } catch (_: CancellationException) {
                // expected
            }
        }
    }

    @Test
    fun `InvalidStatusException maps status codes to expected UiError and UiAction`() {
        data class Case(val status: Int, val expectedError: UiError, val expectedAction: UiAction?)

        val cases = listOf(
            Case(401, UiError.AuthExpired, UiAction.SignInAgain),
            Case(403, UiError.AuthExpired, UiAction.SignInAgain),
            Case(404, UiError.NotFound, null),
            Case(500, UiError.ServerError, UiAction.Retry),
            Case(502, UiError.ServerError, UiAction.Retry),
            Case(503, UiError.ServerError, UiAction.Retry),
            Case(599, UiError.ServerError, UiAction.Retry),
            Case(400, UiError.HttpError, UiAction.Retry),
            Case(429, UiError.HttpError, UiAction.Retry),
        )

        for (case in cases) {
            val mapped = ErrorMapper.map(InvalidStatusException(case.status), isNetworkConnected = true)
            assertEquals("status=${case.status}", case.expectedError, mapped)
            assertEquals("status=${case.status} action", case.expectedAction, mapped.action)
        }
    }

    @Test
    fun `CertificateException in cause chain maps to UntrustedCertificate`() {
        val direct = ErrorMapper.map(CertificateException("untrusted"), isNetworkConnected = true)
        val wrapped = ErrorMapper.map(
            SSLHandshakeException("handshake failed").initCause(CertificateException("pin mismatch")),
            isNetworkConnected = true,
        )

        assertEquals(UiError.UntrustedCertificate, direct)
        assertEquals(null, direct.action)
        assertEquals(UiError.UntrustedCertificate, wrapped)
        assertEquals(null, wrapped.action)
    }

    @Test
    fun `IOException maps to Offline when disconnected and Unreachable when connected`() {
        val directOffline = ErrorMapper.map(IOException("timeout"), isNetworkConnected = false)
        val wrappedOffline = ErrorMapper.map(RuntimeException(IOException("reset")), isNetworkConnected = false)
        val directOnline = ErrorMapper.map(IOException("timeout"), isNetworkConnected = true)
        val wrappedOnline = ErrorMapper.map(RuntimeException(IOException("reset")), isNetworkConnected = true)

        assertEquals(UiError.Offline, directOffline)
        assertEquals(UiAction.Retry, directOffline.action)
        assertEquals(UiError.Offline, wrappedOffline)

        assertEquals(UiError.Unreachable, directOnline)
        assertEquals(UiAction.Retry, directOnline.action)
        assertEquals(UiError.Unreachable, wrappedOnline)
    }

    @Test
    fun `generic RuntimeException maps to Unexpected`() {
        val mapped = ErrorMapper.map(IllegalStateException("boom"), isNetworkConnected = true)

        assertEquals(UiError.Unexpected, mapped)
        assertEquals(UiAction.Retry, mapped.action)
    }
}
