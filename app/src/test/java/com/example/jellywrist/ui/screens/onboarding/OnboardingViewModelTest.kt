package com.example.jellywrist.ui.screens.onboarding

import com.example.jellywrist.data.net.CertificateFetcher
import com.example.jellywrist.data.net.PinRegistry
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.data.repo.ServerRepository
import com.example.jellywrist.support.FakeSettingsRepository
import com.example.jellywrist.support.FakeTokenStore
import com.example.jellywrist.support.OkHttpJellyfinAuthBackend
import com.example.jellywrist.sync.PeriodicSyncArmer
import androidx.lifecycle.viewModelScope
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private lateinit var server: MockWebServer
    private lateinit var tokenStore: FakeTokenStore
    private lateinit var baseUrl: String
    private var viewModelArms = 0

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().removeSuffix("/")
        tokenStore = FakeTokenStore()
        viewModelArms = 0
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    @Test
    fun `a watch-local authentication re-arms the periodic sync`() = runTest {
        // GAP-010, watch-local path: after a sign-out cancelled all sync work, re-onboarding on
        // the watch itself must re-arm — the app only arms at process start.
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        enqueueSuccessfulQuickConnect()

        viewModel.onServerInputChange(baseUrl)
        viewModel.submitServer()
        // first{} rather than advanceUntilIdle: validation runs real MockWebServer I/O
        // the virtual clock cannot drive.
        val state = viewModel.uiState.first { it is OnboardingUiState.Authenticated }
        advanceUntilIdle()

        assertEquals(OnboardingUiState.Authenticated("Avery"), state)
        assertEquals(1, viewModelArms)
    }

    @Test
    fun `http the user did not type waits for approval before Quick Connect`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        enqueueSuccessfulQuickConnect()
        val typed = baseUrl.removePrefix("http://")

        viewModel.onServerInputChange(typed)
        viewModel.submitServer()
        val prompt = viewModel.uiState.first { it is OnboardingUiState.UnencryptedPrompt }
        advanceUntilIdle()

        assertEquals(OnboardingUiState.UnencryptedPrompt(serverInput = typed, serverUrl = baseUrl), prompt)
        assertEquals(prompt, viewModel.uiState.value)
        assertQuickConnectNotRequested()

        viewModel.acceptUnencrypted()
        val state = viewModel.uiState.first { it is OnboardingUiState.Authenticated }
        assertEquals(OnboardingUiState.Authenticated("Avery"), state)
    }

    @Test
    fun `refusing unencrypted http returns to the typed address without signing in`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        enqueueSuccessfulQuickConnect()
        val typed = baseUrl.removePrefix("http://")

        viewModel.onServerInputChange(typed)
        viewModel.submitServer()
        viewModel.uiState.first { it is OnboardingUiState.UnencryptedPrompt }
        viewModel.rejectUnencrypted()
        advanceUntilIdle()

        assertEquals(OnboardingUiState.ServerEntry(typed), viewModel.uiState.value)
        assertQuickConnectNotRequested()
    }

    @Test
    fun `http the user typed goes straight to a code that shows the address`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        server.enqueue(jsonResponse(publicInfoJson()))
        server.enqueue(jsonResponse(quickConnectJson(authenticated = false)))

        viewModel.onServerInputChange(baseUrl)
        viewModel.submitServer()
        val state = viewModel.uiState.first {
            it is OnboardingUiState.QuickConnect || it is OnboardingUiState.UnencryptedPrompt
        }

        assertEquals(baseUrl, (state as OnboardingUiState.QuickConnect).serverUrl)
        // Leaves the entry of a later poll unanswered on purpose: stop polling here.
        viewModel.viewModelScope.cancel()
    }

    /** Every request that reached the server so far was the public, credential-free probe. */
    private fun assertQuickConnectNotRequested() {
        val paths = generateSequence { server.takeRequest(0, TimeUnit.MILLISECONDS) }.map { it.path }.toList()
        assertEquals(emptyList<String?>(), paths.filter { it?.contains("QuickConnect") == true })
    }

    private fun viewModel() = OnboardingViewModel(
        serverRepository = ServerRepository(OkHttpJellyfinAuthBackend()),
        authRepository = AuthRepository(OkHttpJellyfinAuthBackend(), tokenStore),
        settingsRepository = FakeSettingsRepository(),
        certificateFetcher = CertificateFetcher(),
        pinRegistry = PinRegistry(),
        periodicSyncArmer = PeriodicSyncArmer { viewModelArms++ },
    )

    private fun enqueueSuccessfulQuickConnect() {
        server.enqueue(jsonResponse(publicInfoJson()))
        server.enqueue(jsonResponse(quickConnectJson(authenticated = false)))
        server.enqueue(jsonResponse(quickConnectJson(authenticated = true)))
        server.enqueue(jsonResponse(authResultJson()))
    }

    private fun jsonResponse(body: String) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun publicInfoJson() = """
        {"ServerName":"Home Jellyfin","Version":"10.9.11","Id":"server-1","StartupWizardCompleted":true}
    """.trimIndent()

    private fun quickConnectJson(authenticated: Boolean) = """
        {
          "Authenticated": $authenticated,
          "Secret": "secret-abc",
          "Code": "123456",
          "DeviceId": "device-1",
          "DeviceName": "Wear OS Watch",
          "AppName": "JellyWrist",
          "AppVersion": "0.1.0",
          "DateAdded": "2026-08-07T10:00:00.0000000Z"
        }
    """.trimIndent()

    private fun authResultJson() = """
        {
          "User": {
            "Id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
            "Name": "Avery",
            "HasPassword": true,
            "HasConfiguredPassword": true,
            "HasConfiguredEasyPassword": false
          },
          "AccessToken": "token-xyz",
          "ServerId": "server-1"
        }
    """.trimIndent()
}
