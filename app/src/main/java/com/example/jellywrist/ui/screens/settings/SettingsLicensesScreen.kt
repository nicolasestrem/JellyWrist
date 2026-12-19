package com.example.jellywrist.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.jellywrist.R
import com.example.jellywrist.playback.PlayerUiSnapshot
import com.example.jellywrist.ui.components.NowPlayingPill
import com.example.jellywrist.ui.components.WatchCard
import com.example.jellywrist.ui.components.WatchScreenColumn

@Immutable
internal data class ThirdPartyLicenseNotice(
    val key: String,
    val component: String,
    val license: String,
    val copyrightAndNotes: String,
)

internal val THIRD_PARTY_NOTICES: List<ThirdPartyLicenseNotice> = listOf(
    ThirdPartyLicenseNotice(
        key = "jellyfin_sdk",
        component = "Jellyfin SDK for Kotlin (org.jellyfin.sdk:jellyfin-core)",
        license = "GNU LGPL-3.0",
        copyrightAndNotes = "Copyright © Jellyfin Contributors. Linked unmodified via Gradle; you may inspect, modify, or replace this LGPL-3.0 library and rebuild JellyWrist from its public source repository.",
    ),
    ThirdPartyLicenseNotice(
        key = "androidx",
        component = "AndroidX, Jetpack Compose, Wear Compose, Room, Media3, WorkManager, DataStore & Tink",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © The Android Open Source Project & Google LLC.",
    ),
    ThirdPartyLicenseNotice(
        key = "horologist",
        component = "Google Horologist (Audio, Media3, Network Awareness)",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © Google LLC.",
    ),
    ThirdPartyLicenseNotice(
        key = "dagger_hilt",
        component = "Dagger, Hilt & Guava",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © The Dagger Authors & Google LLC.",
    ),
    ThirdPartyLicenseNotice(
        key = "kotlin",
        component = "Kotlin Standard Library & Kotlinx Coroutines / Serialization",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © JetBrains s.r.o. and Kotlin Programming Language contributors.",
    ),
    ThirdPartyLicenseNotice(
        key = "okhttp",
        component = "OkHttp",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © Square, Inc.",
    ),
    ThirdPartyLicenseNotice(
        key = "coil",
        component = "Coil 3",
        license = "Apache-2.0",
        copyrightAndNotes = "Copyright © Coil Contributors.",
    ),
    ThirdPartyLicenseNotice(
        key = "slf4j",
        component = "SLF4J (slf4j-nop)",
        license = "MIT License",
        copyrightAndNotes = "Copyright © 2004–2022 QOS.ch Sarl.",
    ),
)

/**
 * In-app Open-Source Licenses screen reachable from [SettingsScreen].
 *
 * Surfaces MIT attribution for JellyWrist, LGPL-3.0 §4 notice for `org.jellyfin.sdk`,
 * and Apache-2.0 / MIT attributions for bundled runtime libraries.
 */
@Composable
fun SettingsLicensesScreen(
    playerSnapshot: PlayerUiSnapshot,
    onOpenPlayer: () -> Unit,
) {
    val transformationSpec = rememberTransformationSpec()

    WatchScreenColumn {
        if (playerSnapshot.hasQueue) {
            item(key = "licenses_now_playing", contentType = "now_playing_pill") {
                NowPlayingPill(
                    title = playerSnapshot.title,
                    isPlaying = playerSnapshot.isPlaying,
                    onClick = onOpenPlayer,
                    modifier = Modifier.transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }
        }

        item(key = "licenses_title", contentType = "header") {
            Text(
                text = stringResource(R.string.settings_section_licenses),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item(key = "licenses_app_summary", contentType = "summary_card") {
            WatchCard(
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                Text(
                    text = stringResource(R.string.licenses_app_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(
            count = THIRD_PARTY_NOTICES.size,
            key = { index -> "license_${THIRD_PARTY_NOTICES[index].key}" },
            contentType = { "license_card" },
        ) { index ->
            val notice = THIRD_PARTY_NOTICES[index]
            WatchCard(
                modifier = Modifier.transformedHeight(this, transformationSpec),
                transformation = SurfaceTransformation(transformationSpec),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = notice.component,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = notice.license,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = notice.copyrightAndNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
