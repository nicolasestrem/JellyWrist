package com.example.jellywrist.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/**
 * "Aurora" color scheme derived from the default Wear Material3 scheme.
 *
 * Wear 1.6.2 doesn't expose a `darkColorScheme()` factory: we start from the
 * current scheme (dark by default on the watch) and override the roles the UI
 * actually consumes. `copy` keeps the other values consistent.
 */
@Composable
fun jellyWristColorScheme(): ColorScheme {
    // remember(base): a fresh ColorScheme instance on every recomposition invalidated
    // every LocalColorScheme reader in the tree.
    val base = MaterialTheme.colorScheme
    return remember(base) { base.toAuroraScheme() }
}

private fun ColorScheme.toAuroraScheme(): ColorScheme = copy(
    primary = AuroraPrimary,
    primaryContainer = AuroraPrimary,
    onPrimary = AuroraBlack,
    onPrimaryContainer = AuroraBlack,
    secondary = AuroraPrimary,
    secondaryContainer = AuroraSurfaceVariant,
    onSecondary = AuroraBlack,
    onSecondaryContainer = AuroraOnBackground,
    tertiary = AuroraTertiary,
    onTertiary = Color(0xFF001016),
    surfaceContainerLow = AuroraBlack,
    surfaceContainer = AuroraSurface,
    surfaceContainerHigh = AuroraSurfaceVariant,
    onSurface = AuroraOnBackground,
    onSurfaceVariant = AuroraOnSurfaceVariant,
    outline = AuroraOutline,
    outlineVariant = AuroraSurfaceVariant,
    background = AuroraBlack,
    onBackground = AuroraOnBackground,
    error = AuroraError,
    errorContainer = AuroraError,
    onError = Color(0xFF000000),
)

/**
 * The JellyWrist "Aurora" theme.
 *
 * Single injection point: replaces the bare `MaterialTheme {}` previously used
 * in `JellyNav`. Centralizes palette + typography so every screen shares the
 * same identity.
 */
@Composable
fun JellyWristTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = jellyWristColorScheme(),
        typography = JellyWristTypography,
        content = content,
    )
}

// --- Reusable gradient brushes ----------------------------------------------
//
// Singleton Brush instances: a Brush is immutable and sizes itself at draw time, so
// there is no reason to allocate a new one per call.

private val LogoGradientBrush: Brush = Brush.linearGradient(listOf(LogoViolet, LogoMagenta))

private val CoverScrimBrush: Brush = Brush.verticalGradient(
    0.00f to Color.Black.copy(alpha = 0.60f),
    0.45f to Color.Black.copy(alpha = 0.42f),
    1.00f to Color.Black.copy(alpha = 0.75f),
)

/** Violet → magenta gradient of the JellyWrist name. For the logo only (DEC-022). */
fun logoGradient(): Brush = LogoGradientBrush

/** Darkens a full-screen cover enough for white text and controls to stay readable on it. */
fun coverScrim(): Brush = CoverScrimBrush
