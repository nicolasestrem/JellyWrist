package com.example.jellywrist.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.SwitchButtonDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchRow
import com.example.jellywrist.ui.components.WatchRowStyle
import com.example.jellywrist.ui.components.WatchScreenColumn
import com.example.jellywrist.ui.components.formatBytes

/**
 * Focused Settings screen:
 * - `NowPlayingPill` when playback queue is active
 * - Non-interactive Account card
 * - Full-width Wear M3 `SwitchButton` toggles (multi-line capable, zero truncation)
 * - Clickable periodicity stepper row (`6 / 12 / 24 / 48 / 168`)
 * - `"Storage"` -> `settings/storage`
 * - `"Sync log"` -> `settings/log`
 * - `"Sign out"` -> Wear `AlertDialog` confirmation
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
    onRequiresChargingChange: (Boolean) -> Unit,
    onUnmeteredOnlyChange: (Boolean) -> Unit,
    onCyclePeriodicity: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenSyncLog: () -> Unit,
    onSignOut: () -> Unit,
    onOpenLicenses: () -> Unit = {},
) {
    val transformationSpec = rememberTransformationSpec()
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val switchColors = SwitchButtonDefaults.switchButtonColors(
        checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        checkedContentColor = MaterialTheme.colorScheme.onSurface,
        checkedIconColor = MaterialTheme.colorScheme.primary,
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedThumbIconColor = MaterialTheme.colorScheme.primary,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
        checkedTrackBorderColor = MaterialTheme.colorScheme.primary,
        uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        uncheckedContentColor = MaterialTheme.colorScheme.onSurface,
        uncheckedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "settings_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        // Non-interactive Account Card
        item(key = "settings_account", contentType = "account_card") {
            WatchCard(
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.userName ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        state.serverName?.takeIf { it.isNotBlank() }?.let { server ->
                            Text(
                                text = server,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Full-width Wear M3 SwitchButton: Only while charging
        item(key = "settings_charging_only", contentType = "switch_button") {
            SwitchButton(
                checked = state.settings.requiresCharging,
                onCheckedChange = onRequiresChargingChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, transformationSpec),
                colors = switchColors,
                transformation = SurfaceTransformation(transformationSpec),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.settings_charging_only),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }

        // Full-width Wear M3 SwitchButton: Wi-Fi only
        item(key = "settings_unmetered_only", contentType = "switch_button") {
            SwitchButton(
                checked = state.settings.unmeteredOnly,
                onCheckedChange = onUnmeteredOnlyChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .transformedHeight(this, transformationSpec),
                colors = switchColors,
                transformation = SurfaceTransformation(transformationSpec),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.settings_unmetered_only),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }

        // Periodicity clickable row
        item(key = "settings_periodicity", contentType = "action_row") {
            WatchRow(
                label = stringResource(R.string.settings_periodicity, state.settings.periodicityHours),
                leadingIcon = Icons.Rounded.Schedule,
                style = WatchRowStyle.Tonal,
                onClick = onCyclePeriodicity,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Storage -> settings/storage
        item(key = "settings_storage", contentType = "nav_row") {
            WatchRow(
                label = stringResource(R.string.settings_section_storage),
                secondaryLabel = "${formatBytes(state.usedBytes)} / ${formatBytes(state.settings.quotaBytes)}",
                leadingIcon = Icons.Rounded.Storage,
                style = WatchRowStyle.Tonal,
                onClick = onOpenStorage,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Sync log -> settings/log
        item(key = "settings_sync_log", contentType = "nav_row") {
            WatchRow(
                label = stringResource(R.string.settings_section_log),
                leadingIcon = Icons.Rounded.History,
                style = WatchRowStyle.Tonal,
                onClick = onOpenSyncLog,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Open-source licenses -> settings/licenses
        item(key = "settings_licenses", contentType = "nav_row") {
            WatchRow(
                label = stringResource(R.string.settings_section_licenses),
                leadingIcon = Icons.Rounded.Description,
                style = WatchRowStyle.Tonal,
                onClick = onOpenLicenses,
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            )
        }

        // Sign out
        item(key = "settings_sign_out", contentType = "sign_out_row") {
            if (state.signingOut) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_sign_out),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Button(
                    onClick = { showSignOutConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(text = stringResource(R.string.settings_sign_out))
                    }
                }
            }
        }
    }

    AlertDialog(
        visible = showSignOutConfirm,
        onDismissRequest = { showSignOutConfirm = false },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(
                onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                },
            )
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(
                onClick = { showSignOutConfirm = false },
            )
        },
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.settings_sign_out_confirm_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_sign_out_confirm_body),
                textAlign = TextAlign.Center,
            )
        },
    )
}
