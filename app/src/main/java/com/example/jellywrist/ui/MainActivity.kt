package com.example.jellywrist.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText
import com.example.jellywrist.data.auth.AuthBootstrapResult
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.download.DownloadResumer
import com.example.jellywrist.download.ForegroundStartGate
import com.example.jellywrist.ui.nav.JellyNav
import com.example.jellywrist.ui.theme.JellyWristTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var authRepository: AuthRepository

    @Inject lateinit var downloadResumer: DownloadResumer

    @Inject lateinit var foregroundStartGate: ForegroundStartGate

    private val pendingDestination = MutableStateFlow<String?>(null)

    /**
     * POST_NOTIFICATIONS request (Android 13+). Denial is tolerated: downloads
     * still work, only the progress notification is missing (PLAN.md §8 task 14).
     */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* denial tolerated */ }

    /**
     * Recovery point for a queue Android refused to start in the background.
     *
     * A foreground-service start is only reliably permitted while the app is visible, so a
     * sync that ran as background work may have left downloads registered in Media3's index
     * with no service to move them. Being on screen is exactly the moment that is allowed,
     * so anything still pending gets its service here.
     */
    override fun onStart() {
        super.onStart()
        foregroundStartGate.onUiVisible()
        downloadResumer.resumeIfPending()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIntent(intent)
        }
        // Install the Compose root synchronously. Encrypted storage is loaded from
        // within composition so a slow or recovered session can never leave a blank activity.
        setContent {
            val bootstrap by produceState<AuthBootstrapResult?>(initialValue = null) {
                value = authRepository.awaitBootstrap()
            }
            val hasActiveSession by authRepository.hasSessionFlow.collectAsStateWithLifecycle()
            val destination by pendingDestination.collectAsStateWithLifecycle()
            val consumeDestination: () -> Unit = { pendingDestination.value = null }

            when (val current = bootstrap) {
                null -> AuthLoadingScreen()
                else -> {
                    LaunchedEffect(hasActiveSession) {
                        // Contextual rather than on signed-out cold launch: request notification
                        // permission once the user is signed in (either from restored session or
                        // right after completing Quick Connect onboarding).
                        if (hasActiveSession &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    JellyNav(
                        hasSession = hasActiveSession,
                        initialHasSession = current is AuthBootstrapResult.Authenticated,
                        recoveredCorruptStore = (current as? AuthBootstrapResult.SignedOut)
                            ?.recoveredCorruptStore == true,
                        pendingDestination = destination,
                        onConsumeDestination = consumeDestination,
                    )
                }
            }
        }
    }

    private fun handleIntent(intent: Intent?) {
        val destination = intent?.getStringExtra(EXTRA_DESTINATION)
        if (!destination.isNullOrBlank()) {
            pendingDestination.value = destination
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "com.example.jellywrist.extra.DESTINATION"
    }
}

@Composable
private fun AuthLoadingScreen() {
    JellyWristTheme {
        AppScaffold {
            ScreenScaffold(timeText = { TimeText() }) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
