package com.example.jellywrist.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.example.jellywrist.R
import com.example.jellywrist.sync.ConsentPrompt

/**
 * Wear M3 [AlertDialog] handling [ConsentPrompt.Battery] and [ConsentPrompt.Metered]
 * before a manual sync mutates or consumes battery/metered bandwidth.
 */
@Composable
fun ConsentDialog(
    prompt: ConsentPrompt?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        visible = prompt != null,
        onDismissRequest = onDismiss,
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = onConfirm)
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = onDismiss)
        },
        icon = {
            if (prompt != null) {
                Icon(
                    imageVector = when (prompt) {
                        ConsentPrompt.Battery -> Icons.Rounded.BatteryAlert
                        ConsentPrompt.Metered -> Icons.Rounded.CloudOff
                    },
                    contentDescription = null,
                    tint = if (prompt == ConsentPrompt.Battery) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        },
        title = {
            if (prompt != null) {
                Text(
                    text = stringResource(
                        when (prompt) {
                            ConsentPrompt.Battery -> R.string.downloads_battery_confirm
                            ConsentPrompt.Metered -> R.string.downloads_metered_confirm
                        },
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        },
        text = {
            if (prompt != null) {
                Text(
                    text = stringResource(
                        when (prompt) {
                            ConsentPrompt.Battery -> R.string.downloads_battery_warning
                            ConsentPrompt.Metered -> R.string.downloads_metered_warning
                        },
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
