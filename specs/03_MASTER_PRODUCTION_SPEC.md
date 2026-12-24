# Master Production Specification

- Spec version: 0.2
- Status: APPROVED
- Owner: nicolasestrem
- Last reviewed: 2026-08-07

> **Approval basis:** Human answers Q-001=A and Q-004=A (2026-08-07) confirm the authoritative goal and non-goal list (DEC-008); Q-003=C adds REQ-012 (DEC-009); Q-002=B locks DEC-007. The requirement catalogue mirrors LOCKED decisions confirmed by the project owner.

> **Status note (2026-12-18).** The product described in this specification is implemented in a single `:app` Wear OS module (`DEC-018` retired the optional `:mobile` phone companion and folded `:core` back into `:app`). `DEC-010` established Quick Connect as the sole authentication path, `DEC-017` introduced the Watch Launcher Hub UI, and `DEC-019` set the published Play Store `applicationId` to `com.leophir.jellywrist` (`versionName = "1.0.0"`, preserving source namespace `com.example.jellywrist`) alongside LGPL-3.0/Apache-2.0 binary attribution (`THIRD_PARTY_LICENSES.md` + `SettingsLicensesScreen`) and `PRIVACY.md`.

> **Bootstrap-era note (historical).** Architecture and data model are the target design from PLAN.md and were **not yet built** when this catalogue was approved — labelled `[PLANNED]` where applicable. Claims about current state reference verified evidence; claims about future behaviour reference PLAN.md sections and decision IDs. See the status note above.

---

## Purpose and implementation boundary

JellyWrist is a standalone Wear OS application (`:app`, minSdk 34, Wear OS 5+) that synchronises music collections from a Jellyfin server to the watch's local storage and plays them fully offline over Bluetooth headphones without any phone companion app (`DEC-018` supersedes `DEC-013`).

## Product identity and package

- Public product name: **JellyWrist**
- Store subtitle: **Offline Jellyfin music for Wear OS**
- Visual direction: **Orbit Pulse**, an OLED-black sync loop with a music waveform, magenta-violet energy and a restrained cyan highlight.
- Source namespace: `com.example.jellywrist`
- Published Android application ID: `com.leophir.jellywrist` (`DEC-019`)

The Room database name, encrypted preferences, DataStores, worker tags and notification channel identifiers use the `jellywrist` identity (`DEC-016`). `1.0.0` (`com.leophir.jellywrist`) is the first Google Play Store package identity (`DEC-019`).

This specification defines the v1 production contract. It covers authentication, library browsing, download/sync, offline playback, storage management, and the corresponding data model, interfaces, and failure modes. It does not cover a phone companion (`DEC-018`), streaming, transcoding, or multi-server setups — those are explicitly out of scope per PLAN.md §1.3.

## Source-of-truth hierarchy

When sources conflict, use this order and report the conflict:

1. Non-superseded `[LOCKED]` entries in `specs/DECISION_LOG.md`
2. Approved requirements in this document (`specs/03_MASTER_PRODUCTION_SPEC.md`)
3. Approved direction in `specs/02_STRATEGIC_PLAN.md`
4. Verified current-state evidence in `specs/01_PROJECT_CONTEXT.md`
5. Repository implementation, tests, configuration, and observed behaviour
6. Older notes: PLAN.md sections not yet lifted into specs, superseded "Plan A" (`2026-08-05_...`), README, chat history

> **Note:** PLAN.md §0/§1.2 decisions have been lifted into `DECISION_LOG` as DEC-001..DEC-006. PLAN.md remains the detailed design reference until superseded section-by-section by approved specs.

## Requirement catalogue

| ID | Requirement | Decision status | Verification |
|---|---|---|---|
| REQ-001 | Standalone Wear OS app (`:app`); never requires or depends on a paired phone (`DEC-018`). Manifest declares `com.google.android.wearable.standalone=true` and `android.hardware.type.watch` | [LOCKED] | Manifest inspection |
| REQ-002 | Jellyfin access exclusively via official `org.jellyfin.sdk` Kotlin SDK | [LOCKED] | Dependency catalog inspection + code review |
| REQ-003 | Track downloads use `GET /Items/{id}/File` and resume via HTTP Range after interruption (incl. process death / FGS 6h cap) | [LOCKED] | MockWebServer unit tests + instrumented resume test (PLAN.md §10) |
| REQ-004 | No transcoding in v1; unsupported codecs flagged at diff time | [LOCKED] | SyncPlan diff unit tests |
| REQ-005 | Auth: Quick Connect primary, AuthenticateByName fallback; token only in EncryptedSharedPreferences/Keystore, never in Room or logs | [LOCKED] | Code inspection + unit tests |
| REQ-006 | Sync engine converges pinned collections bidirectionally (adds AND removals), refcounted purge via CollectionTrack | [LOCKED] | SyncPlan.diff pure-function unit tests |
| REQ-007 | Automatic sync needs a network only; "only while charging" and "Wi-Fi only" are user settings, off by default (`DEC-021`); manual sync requires explicit high-bandwidth network acquisition (Horologist) + battery warning | [LOCKED] | WorkManager constraint inspection + instrumented test |
| REQ-008 | Storage budget planner keeps usage within a user-visible budget on 8–32 GB shared storage; capacity check precedes enqueue | [FLEXIBLE] | BudgetPlanner.plan unit tests |
| REQ-009 | Playback fully offline via Media3 ExoPlayer in MediaSessionService (Horologist backend); playback attempt without BT audio output triggers system Output Switcher, never watch speaker by accident | [LOCKED] | Emulator/device verification |
| REQ-010 | (M5+) Offline playback events queued in Room `PlaybackReport`, replayed to server on next sync | [DEFERRED] | Unit tests when built |
| REQ-011 | JVM-testable surfaces (DTOs, repositories, SyncPlan.diff, BudgetPlanner.plan) developed TDD; green `testDebugUnitTest` gates every milestone | [LOCKED] | CI `android.yml` |
| REQ-012 | Every Room schema change ships a versioned `Migration`; instrumented migration tests cover each upgrade path; destructive-migration fallback is prohibited in release builds | [LOCKED] | Code inspection + instrumented Room migration tests |

## Invariants and preserved behaviour

1. **Standalone watch app** — the watch operates 100% standalone with no phone companion app (`DEC-018`). `com.google.android.wearable.standalone=true` is unchanged.
2. **SDK-only Jellyfin access** — all Jellyfin API calls go through `org.jellyfin.sdk`. No raw OkHttp calls to Jellyfin endpoints (REQ-002, DEC-001).
3. **Merged M1 behaviour** — server discovery and URL validation from M1 task 2 is preserved and extended; no rework of existing SDK integration code.
4. **CI green gate** — `testDebugUnitTest` and `assembleDebug` must pass before any milestone is declared complete. CI `android.yml` is the authoritative gate (REQ-011).

## Assumptions and open questions

| ID | Category | Content |
|---|---|---|
| ASM-001 | Retired | PLAN.md is the authoritative roadmap — confirmed 2026-08-07 by Q-001=A (DEC-008) |
| ASM-002 | Assumption | Google Pixel Watch runs the app unmodified; also scoped to the lite flavor (DEC-007). Expiry: `installDebug` on a physical device |
| Q-001 | Answered (A) | Template artifact; authoritative goal = PLAN.md roadmap → DEC-008 |
| Q-002 | Answered (B) | Lite = separate reduced-feature build flavor → DEC-007 LOCKED; feature set → Q-006 / GAP-007 |
| Q-003 | Answered (C) | Room-migration discipline → DEC-009 / REQ-012 |
| Q-004 | Answered (A) | Generic exclusions confirmed → DEC-008 |
| Q-005 | Answered (A) | Pull executed; local main matched the prior internal main |
| Q-006 | Open question | Lite flavor cut list and mechanism — blocks lite work only (GAP-007) |

## System architecture and data flow

[PLANNED — not yet built. Verified as planned per PLAN.md §4.]

**High-level flow:**

```
Jellyfin Server
    ↕ (org.jellyfin.sdk, OkHttp 5)
JellyWrist App (Wear OS)
    ├── Auth (Quick Connect / AuthenticateByName) → EncryptedSharedPreferences
    ├── Library Browse → Room cache (Collection, Track)
    ├── Sync Engine (WorkManager pipeline)
    │   ├── Refresh metadata from server
    │   ├── Diff: server ↔ Room (SyncPlan.diff)
    │   ├── Capacity check (BudgetPlanner.plan)
    │   ├── Enqueue downloads (Media3 DownloadManager)
    │   ├── Verify post-download (size match)
    │   └── Purge orphans (refcounted via CollectionTrack)
    └── Offline Playback (Media3 ExoPlayer → MediaSessionService → BT)
```

**Key architectural decisions:**
- Hilt DI throughout (DEC-006)
- Room as local source of truth for metadata and download state
- Media3 DownloadManager for persistent, resumable downloads
- WorkManager for automatic periodic sync; FGS `dataSync` for manual/active sync
- Horologist for media backend (speaker prevention, audio offload, network awareness)

## Data model and migrations

[PLANNED — not yet built. Verified as planned per PLAN.md §7.]

Room entities (single-module `app/`, package `com.example.jellywrist`):

| Entity | Key fields | Purpose |
|---|---|---|
| `Server` | url, name, pinned certificate (optional) | Jellyfin server connection config |
| `Account` | userId, token reference (token itself in EncryptedSharedPreferences) | User session; token never stored in Room (REQ-005) |
| `Collection` | Jellyfin id, type (playlist/album/artist), name, pinned flag, estimated size, last sync date, artist refresh watermark | Pinned content container |
| `Track` | Jellyfin id, tags (title, artist, album, duration, codec, size), local path, status (TO_DOWNLOAD / DOWNLOADING / READY / UNSUPPORTED / ERROR / PENDING_BUDGET) | Individual audio file metadata + download state |
| `CollectionTrack` | collectionId, trackId (composite PK) | N-N link enabling refcounted orphan purge (REQ-006) |
| `PlaybackReport` | eventId, trackId, timestamp, position | Queued playback events for server replay (REQ-010, M5+) |

> **Migration note (REQ-012, DEC-009 — LOCKED 2026-08-07 via Q-003=C):** No Room DB exists yet; the first migration is schema creation. From then on, every schema change ships a versioned `Migration` with an instrumented test covering the upgrade path. `fallbackToDestructiveMigration` — or any data-destructive fallback — is prohibited in release builds.

## Authentication and authorization

[VERIFIED as planned per DEC-002, PLAN.md §3.2]

1. **Quick Connect (primary):** App calls `initiateQuickConnect()` → displays 6-digit code → polls `getQuickConnectState(secret)` → on approval, `authenticateWithQuickConnect(secret)`.
2. **AuthenticateByName (fallback):** Username + password for servers where Quick Connect is disabled.
3. **Token storage:** Access token stored exclusively in `EncryptedSharedPreferences` backed by Android Keystore. Token is never written to Room, logs, or any non-encrypted location (REQ-005).
4. **Startup state:** The watch installs its Compose root before session I/O begins, renders a loading state while bootstrap runs, then renders either the authenticated graph or onboarding. Application warm-up and activity bootstrap share one serialized session read.
5. **Unreadable session recovery:** An empty store is distinct from a recognized Keystore, encrypted-keyset, or decryption failure. For the latter, the app deletes only `jellywrist_auth.xml` and its app-owned master-key alias, preserves Room, settings, downloads, and all unrelated data, and returns to onboarding with a reconnect notice. Exception text and stored values are never logged.
6. **Backup boundary:** `android:allowBackup="false"` is set on the application manifest, and `auth_backup_rules.xml` / `auth_data_extraction_rules.xml` exclude `sharedpref`, `database`, and `file` domains from cloud backup and device transfer (`DEC-019`).
7. **Logout:** Local token revocation + optional deletion of downloaded files (returns app to fresh-install state).
8. **Server-side permissions:** Read-only access to media metadata and files. No server mutation beyond optional playback report submission (M5+).

## Interfaces and contracts

Jellyfin endpoints consumed by the app [VERIFIED: PLAN.md §3.3]:

| Usage | Endpoint | Auth | Notes |
|---|---|---|---|
| Server validation | `GET /System/Info/Public` | None | Discovery/validation |
| Authentication | `POST /Users/AuthenticateByName` + Quick Connect flow (initiate/connect/authorize) | None → token | Via SDK |
| Library navigation | `GET /Items` (filters: `IncludeItemTypes=Playlist,MusicAlbum,MusicArtist,Audio`, pagination, sort) | Token | Browse collections |
| Playlist contents | `GET /Playlists/{id}/Items` | Token | Track listing per playlist |
| **Track download** | `GET /Items/{id}/File` | Token | Range-resumable (HTTP 206), original file, no `Download` permission required |
| Album art | `GET /Items/{id}/Images/Primary` (`fillWidth=200`) | Token | Scaled for watch display (~466 px) |
| Playback report (M5+) | `POST /Sessions/Playing/*`, `POST /Users/{id}/PlayedItems/{id}` | Token | Optional playback state upload |

## User experience requirements

> **Implemented Watch Launcher Hub UI (DEC-017, 2026-12-15, LOCKED; single-module standalone per DEC-018).** The watch UI was
> redesigned from scratch independently of the unapproved `DEC-014` proposal (which is
> superseded and was not adopted).

- **Onboarding flow:** Server discovery/manual URL → opt-in self-signed certificate prompt → Quick Connect code → navigates to `Hub`. When nothing is kept on the watch yet, Home says so and its main button opens the library.
- **Home (`hub`, DEC-022):** Start destination when signed in. The cover of the current track fills the screen, with its title (tap opens `Player`), a large Play/Pause button, and four round buttons along the bottom curve: library, random mix, sync (accent while syncing, red after a failure) and settings. Without a queue the main button opens the library.
- **Library (`browse`, DEC-022):** Three round category buttons (`Playlists`, `Albums`, `Artists`, no flat Songs dump) above round covers that follow the left curve. Collections kept on the watch come first, with a check and what is still missing. Uses lazy per-category refresh, a bounded `40`-item page window with incremental `"Show more"` expansion, and a classified `UiError` message on refresh failure while preserving cached Room rows.
- **Random Mix screen (`random_mix`):** Dedicated configurator for the local random-songs collection (`local-random-songs`) with `50 / 100 / 150 / 200` presets (hard cap `<= 200`), consent-before-mutation via `KeepOnWatchCoordinator`, `Play Mix` / `Remove Mix` actions, up to `10` preview tracks, and a `"View all tracks"` link.
- **Collection detail (`collection/{collectionId}`, DEC-022):** The first page is the full-screen cover with the title, track count or progress, size, and round buttons: play, shuffle, and keep on watch (consent via `KeepOnWatchCoordinator` + `ConsentDialog`) or remove (with confirmation). While nothing is on the watch, keeping it is the main button. The songs follow below, largest in the middle, the current one in the accent color: unsupported-codec notice, bounded `30`-track page window with incremental `"Show more"` expansion, and classified `UiError` message.
- **Sync screen (`sync`):** Storage summary bar (`Used / Quota` + `Free on watch`), dedicated sync status row with stable `"Sync now"` primary CTA (consent via `KeepOnWatchCoordinator`), and bounded queue sections (`<= 15` active downloading/queued rows + overflow count, `<= 5` waiting-for-space and error samples linking to `settings/storage` and `settings/log`, with no flat Ready list or per-track delete button).
- **Player screen (`player`) & discoverability (DEC-022):** Full-screen cover, title/artist, progress ring around the edge (drag to seek, with a time readout while dragging), Play/Pause/Skip, shuffle/repeat, rotary crown volume, and empty-state quick links to `Browse` / `Random Mix`. Reachable from `Hub` in 1 tap, via the compact `NowPlayingPill` at the top of the random mix, sync and settings screens whenever a queue is active, from the media notification (`MediaSession.setSessionActivity`), and from `JellyTile`.
- **Settings (`settings`, `settings/storage`, `settings/log`, `settings/licenses`):** Non-interactive Account card, full-width Wear M3 `SwitchButton` toggles (charging-only, Wi-Fi-only), periodicity stepper (`6 / 12 / 24 / 48 / 168h`), dedicated `settings/storage` quota ring (`Used` vs `Quota` + `+/- 1 GB` stepper + over-quota warning), dedicated `settings/log` (last 10 sync runs), dedicated `settings/licenses` (MIT, GNU LGPL-3.0 `org.jellyfin.sdk`, and Apache-2.0 / MIT third-party attributions), and sign-out `AlertDialog` confirmation.
- **BT output guard:** Play attempt without connected Bluetooth audio → trigger system Output Switcher; never play through watch speaker (DEC-006, REQ-009, PLAN.md §5).
- **Visual design & error classification (DEC-011, DEC-017, DEC-022):** **Aurora** design system (OLED-black base, one lilac accent, white main actions, violet→magenta gradient on the JellyWrist name only, Material vector icons, localized byte units), Wear Compose **Material3** + `SwipeDismissableNavHost`, round music screens (`RoundList`), and `TransformingLazyColumn` + `ScreenScaffold` `contentPadding` clearance (`WatchScreenColumn`) for the other lists, all with rotary crown scrolling, and `ErrorMapper` / `UiError` classified error banners (raw `Throwable.message` stays in Sync Log).

## Background and asynchronous work

[PLANNED per DEC-005, REQ-007]

- **Automatic sync:** `PeriodicWorkRequest` via WorkManager with `NetworkType.CONNECTED`. The user settings "only while charging" and "Wi-Fi only", off by default (`DEC-021`), add `setRequiresCharging(true)` and `NetworkType.UNMETERED`. Configurable periodicity (default daily). Off the charger, Doze can delay it.
- **Manual sync:** Explicit user action from Sync/Collection/Random Mix screens via `KeepOnWatchCoordinator`. Low battery and metered network conditions require explicit per-request user confirmation on the watch (`ConsentDialog`) before Room mutations or queue resume (`DEC-017`, `GAP-020`). An authorized pass acquires high-bandwidth network via Horologist `network-awareness` and resumes the Media3 queue, even when Wi-Fi is already active and the watch is not charging. If Wi-Fi cannot be acquired on a metered connection without metered consent, the pass ends cleanly and exposes `SyncBlockers.METERED_CONFIRMATION_REQUIRED`. Automatic sync follows the user's charging and Wi-Fi settings.
- **FGS `dataSync`:** Foreground service with `dataSync` type for active download operations. Subject to Android 15+ 6-hour cap.
- **FGS cap mitigation:** When cap expires, WorkManager re-arms the sync cycle. Media3 `DownloadManager` resumes partial downloads via HTTP Range from the byte offset where interruption occurred. UI displays "Sync paused — will resume" rather than failure (DEC-005).
- **Network changes during sync:** Metered network detected during active sync → pause + notification. Return to unmetered → auto-resume. Manual sync on metered → cap + prompt (Horologist network-awareness, PLAN.md task 12).

## Storage and retention

[PLANNED per REQ-008, PLAN.md §4.4]

- **Location:** App-private internal storage (`filesDir`). No `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` permissions. Files cleaned up automatically on app uninstall.
- **Budget:** User-configurable quota (default ~6 GB on a 32 GB Wear OS watch). Dedicated storage gauge shows used / quota / free disk.
- **Capacity check:** `BudgetPlanner.plan()` runs before enqueue. `SyncEngine` prioritizes user-selected pinned collections (`!localOnly`) ahead of the capped (`<= 200` tracks) local random mix so playlists claim remaining capacity first. If download batch exceeds budget: partial queue + visible alert. Never silent failure.
- **Artist batching:** "Download all" for an artist resolves albums greedily up to budget cap. Remaining albums get status `PENDING_BUDGET` and auto-release when space frees (PLAN.md §4.4).
- **Orphan purge:** Track removed from all pinned collections (including when the last pinned collection is unpinned) → file deleted (refcounted via `CollectionTrack` n-n table, REQ-006). The playback queue drops the track at once, without waiting for the file to be deleted.
- **Storage full:** Sync stops, user sees warning, must free space or adjust quota before sync resumes.

## Configuration and secrets

| Item | Location | Notes |
|---|---|---|
| Jellyfin access token | `EncryptedSharedPreferences` (Android Keystore) | Never in Room, logs, or plaintext (REQ-005) |
| SDK directory | `local.properties` `sdk.dir` | Standard Android SDK path; not committed |
| Sync constraints | DataStore | Charge + Wi-Fi defaults; configurable in Settings |
| Storage quota | DataStore | Configurable slider in Settings |
| Server URL / cert | Room `Server` entity | URL is not a secret; certificate pin is opt-in |

> **No secret values are recorded in this specification or any `/specs` file.**

## Observability and operations

**Current state: none beyond logs** `[MISSING]`.

- No crash reporting, analytics, or tracing SDK is integrated.
- Android Logcat output (`JellySync`, `JellyAuth`) and the in-app Sync Log (`SettingsLogScreen`, showing the last 10 runs persisted in `SyncLogEntity`) are the current observability surfaces.
- No remote telemetry is planned for v1.
- CI `android.yml` provides build/test signal; no performance or battery monitoring infrastructure exists.

> This is a gap — no observability tooling exists. Not blocking for bootstrap; should be addressed before release (M6).

## Security and privacy

- **TLS:** Public certificates validated by default. Self-signed certificates handled via opt-in certificate pinning (per-server, explicit user action). Global TLS bypass is never used (DEC-006).
- **Token handling:** Access token stored in `EncryptedSharedPreferences` backed by hardware-backed Keystore. Token never persisted in Room, shared preferences (non-encrypted), logs, or files.
- **Storage:** All downloaded files in app-private `filesDir` — inaccessible to other apps without root.
- **Network:** All Jellyfin communication over HTTPS where available; HTTP allowed only for local network discovery (UDP 7359 + manual URL entry for LAN servers). Plain HTTP the user did not type is used only after their approval, and the address in use is shown with its protocol (DEC-020).
- **Permissions:** No storage permissions requested. Only `INTERNET`, `WAKE_LOCK`, `FOREGROUND_SERVICE` (types `dataSync` + `mediaPlayback`), `POST_NOTIFICATIONS`.
- **No analytics/tracking:** No third-party analytics, no telemetry SDKs, no advertising identifiers.


## Phone companion app (retired — DEC-018)

Superseded on 2026-12-18 by `DEC-018`: the `:mobile` phone companion app, Wearable Data Layer services, and wire protocol were completely removed and `:core` was merged back into `:app`. JellyWrist operates exclusively as a standalone single-module Wear OS watch application.

## Testing and verification

[VERIFIED per REQ-011, PLAN.md §10]

| Test tier | Scope | Method |
|---|---|---|
| **JVM unit** (fast) | DTOs, serialization, Jellyfin client via MockWebServer, repository cache/network interplay, `SyncPlan.diff`, `BudgetPlanner.plan` | TDD; green before each milestone |
| **Instrumented** (emulator) | Room migrations, DataStore persistence, download resume after process kill (`DownloadManager` survives kill) | Wear OS round emulator (API 34/36) |
| **Manual device matrix** | End-to-end scenarios | 1× emulator (round), 1× physical watch, 1× BT headphones |

**Manual scenarios (PLAN.md §10):**
1. Cold start → browse → download an album
2. Sync a collection on charge+Wi-Fi overnight
3. Cut network mid-sync → restore → observe auto-resume
4. Server-side deletion → trigger recon → local file removed
5. Insufficient space → refusal dialog / partial queue
6. 30 min offline playback → no speaker leak

**CI gate:** `.\gradlew.bat assembleDebug testDebugUnitTest` on every push to `main` and on PRs (`.github/workflows/android.yml`) [VERIFIED].

## Delivery, rollout, and rollback

- **Build:** `.\gradlew.bat assembleDebug` produces installable APK.
- **Install:** `.\gradlew.bat installDebug` (ADB/Wi-Fi deploy to connected device or emulator).
- **CI:** `.github/workflows/android.yml` runs `assembleDebug` + `testDebugUnitTest` on push/PR [VERIFIED].
- **Distribution:** Side-load only. No Play Store, no signed release builds at this stage. Distribution channel is an open question (PLAN.md §12).
- **Rollback:** No production users exist. Rollback = discard local build. No migration, no data loss risk.
- **No OTA updates:** App updates via fresh `installDebug` during development.

## Failure modes

| Failure | Detection | Response |
|---|---|---|
| **FGS 6h cap** | System kills `dataSync` foreground service | WorkManager re-arms sync cycle; DownloadManager resumes via Range from last byte offset; UI shows "paused, will resume" (DEC-005) |
| **Storage full** | `BudgetPlanner.plan()` or `StatFs` reports insufficient space | Sync stops; visible warning in Downloads screen; user must free space or adjust quota. No silent failure (REQ-008) |
| **Offline server** | Network unreachable or DNS failure during sync | Sync pauses; retries on next WorkManager cycle or manual trigger; already-downloaded content remains playable |
| **Manual Wi-Fi acquisition denied** | High-bandwidth lease denied, active network metered, and no explicit consent | Finish the request without retry; expose `SyncBlockers.METERED_CONFIRMATION_REQUIRED`; watch UI prompts for explicit metered consent before re-running |
| **Process death during download** | DownloadManager persists state across process death | Resume from byte offset on next sync/enqueue (Media3 feature) |
| **Unsupported codec** | Codec field in Jellyfin metadata checked at diff time | Track flagged as `UNSUPPORTED` in Room; visible in UI; not enqueued for download (DEC-004) |
| **Corrupted download** | Post-download size verification vs. `Content-Length` / server metadata | File deleted; re-enqueued with backoff retry |
| **Self-signed certificate** | TLS handshake failure | Prompt for opt-in certificate pinning; never bypass TLS globally (DEC-006) |
| **Auth token expiry** | 401 response from Jellyfin | Re-authentication flow (Quick Connect or login) |
| **Unreadable encrypted session** | Recognized Keystore, keyset, or decryption failure while loading `jellywrist_auth.xml` | Remove only the encrypted session preferences and app-owned key alias; preserve all other local data; show onboarding with a reconnect notice |

## Definition of done for v1

A v1 release is done when all of the following are true:

1. All REQ-001 through REQ-009 requirements have passing verification evidence (unit tests, instrumented tests, or device checks as specified in the requirement catalogue).
2. CI `android.yml` is green on the release candidate commit.
3. The app installs and runs on a physical Wear OS 5+ device (emulator acceptable for bootstrap, physical required for M6).
4. **Core scenario:** A user can pin a playlist → the playlist fully downloads → they can play the entire playlist offline with Bluetooth headphones, with no phone connected and no network available.
5. **Resume scenario:** A download interrupted (process kill or FGS cap) resumes correctly from the interruption point on the next sync cycle.
6. **Convergence scenario:** Server-side changes (track added to / removed from a pinned collection) are reflected locally after the next automatic sync cycle.
7. **No silent failures:** Every error condition listed in Failure modes produces a visible user-facing signal.
8. No `[MISSING]` or `[UNVERIFIED]` items remain in the sections governing delivered behaviour.
9. `specs/05_BUILD_REVIEW.md` contains a PASS verdict from an independent review.
