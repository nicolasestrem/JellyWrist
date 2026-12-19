package com.example.jellywrist.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.example.jellywrist.data.repo.LibraryRepository
import com.example.jellywrist.ui.screens.browse.BrowseScreen
import com.example.jellywrist.ui.screens.browse.BrowseViewModel
import com.example.jellywrist.ui.screens.hub.HubScreen
import com.example.jellywrist.ui.screens.hub.HubViewModel
import com.example.jellywrist.ui.screens.library.CollectionDetailScreen
import com.example.jellywrist.ui.screens.library.CollectionDetailViewModel
import com.example.jellywrist.ui.screens.onboarding.OnboardingContent
import com.example.jellywrist.ui.screens.onboarding.OnboardingUiState
import com.example.jellywrist.ui.screens.onboarding.OnboardingViewModel
import com.example.jellywrist.ui.screens.player.PlayerScreen
import com.example.jellywrist.ui.screens.player.PlayerViewModel
import com.example.jellywrist.ui.screens.random.RandomMixScreen
import com.example.jellywrist.ui.screens.random.RandomMixViewModel
import com.example.jellywrist.ui.screens.settings.SettingsLicensesScreen
import com.example.jellywrist.ui.screens.settings.SettingsLogScreen
import com.example.jellywrist.ui.screens.settings.SettingsScreen
import com.example.jellywrist.ui.screens.settings.SettingsStorageScreen
import com.example.jellywrist.ui.screens.settings.SettingsViewModel
import com.example.jellywrist.ui.screens.sync.SyncScreen
import com.example.jellywrist.ui.screens.sync.SyncViewModel
import com.example.jellywrist.ui.theme.JellyWristTheme

/**
 * Navigation routes for the Watch Launcher Hub + Push Destinations graph.
 */
object JellyRoutes {
    const val ONBOARDING = "onboarding"
    const val HUB = "hub"
    const val PLAYER = "player"
    const val BROWSE = "browse"
    const val RANDOM_MIX = "random_mix"
    const val COLLECTION_DETAIL = "collection/{collectionId}"
    const val ARG_COLLECTION_ID = "collectionId"
    const val SYNC = "sync"
    const val SETTINGS = "settings"
    const val SETTINGS_STORAGE = "settings/storage"
    const val SETTINGS_LOG = "settings/log"
    const val SETTINGS_LICENSES = "settings/licenses"

    fun collectionDetail(collectionId: String) = "collection/$collectionId"
}

/**
 * Pure deep-link target filter enforcing the signed-out onboarding guard (DEC-017).
 *
 * Returns the validated route (`player` or `sync`) only when the user has an active
 * session and is not currently on [JellyRoutes.ONBOARDING]; otherwise returns `null`.
 */
internal fun resolveDeepLinkDestination(
    hasSession: Boolean,
    currentRoute: String?,
    destination: String?,
): String? {
    if (destination.isNullOrBlank()) return null
    if (!hasSession || currentRoute == JellyRoutes.ONBOARDING) return null
    return if (destination == JellyRoutes.PLAYER || destination == JellyRoutes.SYNC) {
        destination
    } else {
        null
    }
}

/**
 * Root Wear navigation host.
 *
 * Uses [SwipeDismissableNavHost] inside [AppScaffold] and [JellyWristTheme].
 * Enforces the signed-out deep-link guard so a stale notification or Tile intent
 * never navigates an unauthenticated watch past [JellyRoutes.ONBOARDING].
 */
@Composable
fun JellyNav(
    hasSession: Boolean,
    recoveredCorruptStore: Boolean = false,
    pendingDestination: String? = null,
    onConsumeDestination: () -> Unit = {},
) {
    val navController = rememberSwipeDismissableNavController()
    val start = remember(hasSession) {
        if (hasSession) JellyRoutes.HUB else JellyRoutes.ONBOARDING
    }
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playerSnapshot by playerViewModel.snapshot.collectAsStateWithLifecycle()

    LaunchedEffect(pendingDestination, hasSession) {
        val destination = pendingDestination ?: return@LaunchedEffect
        val target = resolveDeepLinkDestination(
            hasSession = hasSession,
            currentRoute = navController.currentDestination?.route,
            destination = destination,
        )
        if (target != null) {
            navController.navigate(target) {
                popUpTo(JellyRoutes.HUB) { inclusive = false }
                launchSingleTop = true
            }
        }
        onConsumeDestination()
    }

    JellyWristTheme {
        AppScaffold {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = start,
            ) {
                composable(JellyRoutes.ONBOARDING) {
                    val viewModel: OnboardingViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(state) {
                        if (state is OnboardingUiState.Authenticated) {
                            navController.navigate(JellyRoutes.HUB) {
                                popUpTo(JellyRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    }

                    ScreenScaffold(timeText = { TimeText() }) {
                        OnboardingContent(
                            state = state,
                            recoveredCorruptStore = recoveredCorruptStore,
                            onServerInputChange = viewModel::onServerInputChange,
                            onSubmitServer = viewModel::submitServer,
                            onTrustCertificate = viewModel::trustCertificate,
                            onRejectCertificate = viewModel::rejectCertificate,
                            onRetry = viewModel::retry,
                        )
                    }
                }

                composable(JellyRoutes.HUB) {
                    val viewModel: HubViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    HubScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onCollectionClick = { collectionId ->
                            navController.navigate(JellyRoutes.collectionDetail(collectionId))
                        },
                        onOpenBrowse = { navController.navigate(JellyRoutes.BROWSE) },
                        onOpenRandomMix = { navController.navigate(JellyRoutes.RANDOM_MIX) },
                        onOpenSync = { navController.navigate(JellyRoutes.SYNC) },
                        onOpenSettings = { navController.navigate(JellyRoutes.SETTINGS) },
                    )
                }

                composable(JellyRoutes.PLAYER) {
                    PlayerScreen(
                        snapshot = playerSnapshot,
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onNext = playerViewModel::next,
                        onPrevious = playerViewModel::previous,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onRotaryDelta = playerViewModel::onRotaryDelta,
                        onSeekTo = playerViewModel::seekTo,
                        onOpenBrowse = { navController.navigate(JellyRoutes.BROWSE) },
                        onOpenRandomMix = { navController.navigate(JellyRoutes.RANDOM_MIX) },
                    )
                }

                composable(JellyRoutes.BROWSE) {
                    val viewModel: BrowseViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    BrowseScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onCategoryChange = viewModel::selectCategory,
                        onRefresh = viewModel::refresh,
                        onShowMore = viewModel::showMore,
                        onCollectionClick = { collectionId ->
                            navController.navigate(JellyRoutes.collectionDetail(collectionId))
                        },
                        onOpenSettings = { navController.navigate(JellyRoutes.SETTINGS) },
                    )
                }

                composable(JellyRoutes.RANDOM_MIX) {
                    val viewModel: RandomMixViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    RandomMixScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onSelectCount = viewModel::selectCount,
                        onSyncMix = viewModel::syncMix,
                        onConfirmConsent = viewModel::confirmConsent,
                        onDismissConsent = viewModel::dismissConsent,
                        onPlayMix = {
                            playerViewModel.playCollection(LibraryRepository.RANDOM_COLLECTION_ID, 0)
                            navController.navigate(JellyRoutes.PLAYER)
                        },
                        onRemoveMix = viewModel::removeMix,
                        onViewAllTracks = {
                            navController.navigate(
                                JellyRoutes.collectionDetail(LibraryRepository.RANDOM_COLLECTION_ID),
                            )
                        },
                        onOpenSettings = { navController.navigate(JellyRoutes.SETTINGS) },
                    )
                }

                composable(
                    route = JellyRoutes.COLLECTION_DETAIL,
                    arguments = listOf(
                        navArgument(JellyRoutes.ARG_COLLECTION_ID) {
                            type = NavType.StringType
                        },
                    ),
                ) {
                    val viewModel: CollectionDetailViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    CollectionDetailScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onTogglePinned = viewModel::togglePinned,
                        onConfirmConsent = viewModel::confirmConsent,
                        onDismissConsent = viewModel::dismissConsent,
                        onRefresh = viewModel::refresh,
                        onShowMore = viewModel::showMore,
                        onPlayCollection = {
                            playerViewModel.playCollection(viewModel.collectionId, 0)
                            navController.navigate(JellyRoutes.PLAYER)
                        },
                        onTrackClick = { index ->
                            playerViewModel.playCollection(viewModel.collectionId, index)
                            navController.navigate(JellyRoutes.PLAYER)
                        },
                        onOpenSettings = { navController.navigate(JellyRoutes.SETTINGS) },
                    )
                }

                composable(JellyRoutes.SYNC) {
                    val viewModel: SyncViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    SyncScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onSyncNow = viewModel::syncNow,
                        onConfirmConsent = viewModel::confirmConsent,
                        onDismissConsent = viewModel::dismissConsent,
                        onOpenStorageSettings = { navController.navigate(JellyRoutes.SETTINGS_STORAGE) },
                        onOpenSyncLog = { navController.navigate(JellyRoutes.SETTINGS_LOG) },
                    )
                }

                composable(JellyRoutes.SETTINGS) {
                    val viewModel: SettingsViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    SettingsScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onRequiresChargingChange = viewModel::setRequiresCharging,
                        onUnmeteredOnlyChange = viewModel::setUnmeteredOnly,
                        onCyclePeriodicity = viewModel::cyclePeriodicity,
                        onOpenStorage = { navController.navigate(JellyRoutes.SETTINGS_STORAGE) },
                        onOpenSyncLog = { navController.navigate(JellyRoutes.SETTINGS_LOG) },
                        onOpenLicenses = { navController.navigate(JellyRoutes.SETTINGS_LICENSES) },
                        onSignOut = {
                            viewModel.signOut {
                                navController.navigate(JellyRoutes.ONBOARDING) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        },
                    )
                }

                composable(JellyRoutes.SETTINGS_STORAGE) {
                    val viewModel: SettingsViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    SettingsStorageScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                        onQuotaChange = viewModel::setQuotaBytes,
                    )
                }

                composable(JellyRoutes.SETTINGS_LOG) {
                    val viewModel: SettingsViewModel = hiltViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()

                    SettingsLogScreen(
                        state = state,
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                    )
                }

                composable(JellyRoutes.SETTINGS_LICENSES) {
                    SettingsLicensesScreen(
                        playerSnapshot = playerSnapshot,
                        onOpenPlayer = { navController.navigate(JellyRoutes.PLAYER) },
                    )
                }
            }
        }
    }
}
