# Privacy Policy for JellyWrist

**Effective date:** 2026-04-18  
**Application package:** `com.leophir.jellywrist`  
**Repository:** https://github.com/nicolasestrem/JellyWrist

## Overview

JellyWrist is a standalone Wear OS offline music client that connects to a Jellyfin media server configured by the user. JellyWrist is an independent open-source project and is not affiliated with, endorsed by, or operated by the Jellyfin project.

JellyWrist operates directly between your watch and the Jellyfin server you choose. The developer does not operate any backend server, relay, cloud account system, or telemetry endpoint for the application.

## Data We Do Not Collect

JellyWrist does **not** collect, transmit, share, or sell any personal or usage data to the developer or to any third party:

- **Zero analytics or usage telemetry** (no screen tracking, event logging, or behavioral profiling).
- **Zero crash-reporting telemetry** sent to external services.
- **Zero advertising SDKs or tracking identifiers** (no Advertising ID access).
- **Zero developer-operated servers** — the developer never receives your server address, credentials, library metadata, listening history, or device identifiers.

## Data Stored Locally on Your Watch

To function offline on Wear OS, JellyWrist stores the following data exclusively inside the application's private sandbox on your watch:

- **Server & application state (Room & Jetpack DataStore):**
  - Your configured Jellyfin server base URL.
  - An optional SHA-256 TLS certificate fingerprint, stored only if you explicitly inspect and approve a self-signed or private-CA certificate on your server.
  - Selected music collections/playlists, synced track catalog metadata, storage quota and sync preferences, sync status logs, and your local playback queue/position.
- **Authentication credentials (Android Keystore + EncryptedSharedPreferences):**
  - After you sign in (via username/password or Jellyfin Quick Connect), your password is never stored.
  - The resulting Jellyfin session access token (alongside user ID and server device ID) is stored exclusively in Android Keystore-backed `EncryptedSharedPreferences` (`jellywrist_auth.xml`). It is never written to plaintext files, the Room database, or application logs.
- **Offline media cache (app-private storage):**
  - Downloaded audio tracks and album/track cover art are stored inside app-private directories (`filesDir` and internal cache) so they can be played offline without a phone or network connection.
- **Cloud backup disabled:**
  - Android Auto Backup and cloud device-to-device data extraction are disabled (`android:allowBackup="false"`, with explicit backup/data-extraction exclusion rules) so your encrypted session token and private server configuration are not uploaded to cloud backup providers.

## Network Communication

All network traffic initiated by JellyWrist goes **solely and directly** between your Wear OS watch and the Jellyfin server you configure:

- **Jellyfin API & media downloads:** HTTPS (recommended) or user-configured local LAN HTTP connections to authenticate, browse libraries, sync metadata, and download audio tracks and cover art.
- **Local LAN server discovery:** When initiated during onboarding, JellyWrist sends a local network UDP broadcast on port `7359` (the standard Jellyfin auto-discovery protocol) to locate Jellyfin servers on your local network.

Your Jellyfin server operator governs how your server logs or processes requests made using your account.

## Permissions Used

JellyWrist requests only the Android / Wear OS permissions required for offline music sync and Bluetooth playback:

- `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` — connect to your Jellyfin server and detect Wi-Fi / high-bandwidth network availability for syncing.
- `android.permission.WAKE_LOCK` — keep the CPU awake while active media downloads or offline audio playback are running.
- `android.permission.FOREGROUND_SERVICE` with `FOREGROUND_SERVICE_DATA_SYNC` — run user-visible offline library synchronization and track downloads.
- `android.permission.FOREGROUND_SERVICE` with `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — run background audio playback to paired Bluetooth headphones or speakers via Media3 `MediaSessionService`.
- `android.permission.POST_NOTIFICATIONS` — display download progress and media playback status notifications on Wear OS (Android 13+).

JellyWrist does **not** request shared/external storage, location, microphone, camera, contacts, phone state, or body-sensor/health permissions.

## Data Retention and Deletion

All data remains on your watch under your control:

- **Sign out in-app:** Choosing **Sign out** in JellyWrist Settings immediately wipes the encrypted session token (`jellywrist_auth.xml`), clears approved TLS pins, deletes the local Room catalog, settings, and playback queue, and purges all downloaded audio files and cached cover art from the watch.
- **Uninstalling the app:** Uninstalling JellyWrist from Wear OS permanently deletes the entire app-private sandbox, including all credentials, databases, preferences, and downloaded media.

## Changes to This Privacy Policy

Material updates to this Privacy Policy will be committed to `PRIVACY.md` in the public source repository alongside the corresponding release notes.

## Contact

For privacy questions, issues, or requests regarding JellyWrist, please open an issue on GitHub:  
https://github.com/nicolasestrem/JellyWrist/issues
