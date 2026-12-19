package com.example.jellywrist.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JellyNavDeepLinkTest {

    @Test
    fun `signed-out watch blocks player and sync deep links`() {
        assertNull(
            resolveDeepLinkDestination(
                hasSession = false,
                currentRoute = null,
                destination = JellyRoutes.PLAYER,
            ),
        )
        assertNull(
            resolveDeepLinkDestination(
                hasSession = false,
                currentRoute = JellyRoutes.ONBOARDING,
                destination = JellyRoutes.SYNC,
            ),
        )
    }

    @Test
    fun `onboarding route blocks deep links even if session just became available`() {
        assertNull(
            resolveDeepLinkDestination(
                hasSession = true,
                currentRoute = JellyRoutes.ONBOARDING,
                destination = JellyRoutes.PLAYER,
            ),
        )
    }

    @Test
    fun `signed-in watch allows player and sync deep links and rejects unknown routes`() {
        assertEquals(
            JellyRoutes.PLAYER,
            resolveDeepLinkDestination(
                hasSession = true,
                currentRoute = JellyRoutes.HUB,
                destination = JellyRoutes.PLAYER,
            ),
        )
        assertEquals(
            JellyRoutes.SYNC,
            resolveDeepLinkDestination(
                hasSession = true,
                currentRoute = JellyRoutes.BROWSE,
                destination = JellyRoutes.SYNC,
            ),
        )
        assertNull(
            resolveDeepLinkDestination(
                hasSession = true,
                currentRoute = JellyRoutes.HUB,
                destination = "settings/storage",
            ),
        )
    }
}
