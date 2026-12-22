package com.example.jellywrist.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JellyNavDeepLinkTest {

    @Test
    fun `signed-out watch discards player and sync deep links`() {
        assertEquals(
            DeepLinkDecision.Discard,
            evaluateDeepLink(
                hasSession = false,
                currentRoute = null,
                destination = JellyRoutes.PLAYER,
            ),
        )
        assertEquals(
            DeepLinkDecision.Discard,
            evaluateDeepLink(
                hasSession = false,
                currentRoute = JellyRoutes.ONBOARDING,
                destination = JellyRoutes.SYNC,
            ),
        )
        assertNull(resolveDeepLinkDestination(false, JellyRoutes.HUB, JellyRoutes.PLAYER))
    }

    @Test
    fun `signed-in watch waits until NavHost attaches and leaves onboarding before consuming deep link`() {
        assertEquals(
            DeepLinkDecision.Wait,
            evaluateDeepLink(
                hasSession = true,
                currentRoute = null,
                destination = JellyRoutes.PLAYER,
            ),
        )
        assertEquals(
            DeepLinkDecision.Wait,
            evaluateDeepLink(
                hasSession = true,
                currentRoute = JellyRoutes.ONBOARDING,
                destination = JellyRoutes.PLAYER,
            ),
        )
    }

    @Test
    fun `first-run onboarding followed by mid-session sign-in unlocks deep links in singleTask activity`() {
        // 1. Cold start signed out: stale Tile/notification tap is discarded.
        var hasSession = false
        var currentRoute: String? = JellyRoutes.ONBOARDING
        assertEquals(
            DeepLinkDecision.Discard,
            evaluateDeepLink(hasSession, currentRoute, JellyRoutes.PLAYER),
        )

        // 2. Quick Connect completes: AuthRepository.hasSessionFlow flips true while route transitions.
        hasSession = true
        assertEquals(
            DeepLinkDecision.Wait,
            evaluateDeepLink(hasSession, currentRoute, JellyRoutes.PLAYER),
        )

        // 3. NavHost arrives on HUB: onNewIntent deep links to PLAYER and SYNC now navigate.
        currentRoute = JellyRoutes.HUB
        assertEquals(
            DeepLinkDecision.Navigate(JellyRoutes.PLAYER),
            evaluateDeepLink(hasSession, currentRoute, JellyRoutes.PLAYER),
        )
        assertEquals(
            DeepLinkDecision.Navigate(JellyRoutes.SYNC),
            evaluateDeepLink(hasSession, currentRoute, JellyRoutes.SYNC),
        )

        // 4. User signs out in Settings: live hasSession flips false, blocking deep links again.
        hasSession = false
        currentRoute = JellyRoutes.ONBOARDING
        assertEquals(
            DeepLinkDecision.Discard,
            evaluateDeepLink(hasSession, currentRoute, JellyRoutes.PLAYER),
        )
    }

    @Test
    fun `signed-in watch rejects unknown deep-link routes`() {
        assertEquals(
            DeepLinkDecision.Discard,
            evaluateDeepLink(
                hasSession = true,
                currentRoute = JellyRoutes.HUB,
                destination = JellyRoutes.SETTINGS_STORAGE,
            ),
        )
    }
}
