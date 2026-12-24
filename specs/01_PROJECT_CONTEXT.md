# Project Context

## Summary
JellyWrist is a standalone Wear OS application (single Gradle module `:app`, `minSdk = 34`, Wear OS 5+) that syncs music collections from a Jellyfin media server for fully-offline Bluetooth playback without a phone (`DEC-018` retired the earlier `DEC-013` `:mobile` phone companion and folded `:core` back into `:app`). The public brand and source namespace changed from JellyWatch to JellyWrist on 2026-08-11 (`DEC-012`); local persistence and scheduling identifiers use the `jellywrist` identity (`DEC-016`), and the published Google Play Store `applicationId` is `com.leophir.jellywrist` (`versionName = "1.0.0"`, `versionCode = 1`, `DEC-019`) while preserving the `com.example.jellywrist` Kotlin source namespace.

The project is licensed under MIT (`Copyright (c) 2026 nicolasestrem`), with full third-party attributions (including GNU LGPL-3.0 + GPL-3.0 for `org.jellyfin.sdk`) in `THIRD_PARTY_LICENSES.md` and `SettingsLicensesScreen`.

## Users and stakeholders
- **End user**: Wears a Wear OS 5+ smartwatch and wants their Jellyfin music library available offline over Bluetooth headphones without needing a phone [VERIFIED: `README.md`, REQ-001, `DEC-018`].
- **Jellyfin server owner**: Runs a Jellyfin instance (self-hosted or remote). The client must not mutate server-side data beyond optional playback reports; playback reporting itself is still deferred (REQ-010) [VERIFIED: PLAN.md §3, DEC-006, `SyncEngine.kt`].
- **Developer / repo owner**: nicolasestrem. Author of the specs, the repository contract, and the implementation; the attribution is intentional public metadata [VERIFIED: `AGENTS.md`, `specs/DECISION_LOG.md`, `LICENSE`].

## Current or starting state
1. **Single Gradle module (`:app`)** — standalone Wear OS watch application (`DEC-018` removed `:mobile` and merged `:core` into `:app`) [VERIFIED: `settings.gradle.kts`, `app/build.gradle.kts`].
2. **Application shell and UI** — Hilt DI graph, Wear Compose `SwipeDismissableNavHost`, Watch Launcher Hub (`hub`) + push destinations (`onboarding`, `browse`, `random_mix`, `collection/{collectionId}`, `sync`, `player`, `settings`, `settings/storage`, `settings/log`, `settings/licenses`), the Aurora theme, round music screens (`DEC-022`), `NowPlayingPill` player access on the list screens, classified `ErrorMapper` errors, and a "Resume playback" Tile under package `com.leophir.jellywrist` (Kotlin namespace `com.example.jellywrist`) [VERIFIED: local source tree, `DEC-017`, `DEC-019`].
3. **Authentication, Room database, sync, download, and playback are implemented** (detailed below) [VERIFIED: local source tree, `CHANGELOG.md`].

## Verified stack and dependencies
[VERIFIED: `gradle/libs.versions.toml`, `settings.gradle.kts`, `app/build.gradle.kts`]

| Component | Version / Detail |
|---|---|
| AGP | 9.5.3 |
| Kotlin | 2.5.0 |
| KSP | 2.3.14 (active; kapt not used) |
| Hilt | 2.61 (DI) |
| Compose BOM | 2026.06.01 |
| Wear Compose | material3/foundation/navigation 1.6.2 |
| Room | 2.8.5 (schema v2, exported JSON) |
| Media3 | 1.7.1 (pinned to the version Horologist 0.7.15 is compiled against) |
| Horologist | 0.7.15 |
| WorkManager | 2.12.0 |
| DataStore | 1.3.0 |
| Jellyfin SDK | 1.8.12 (GNU LGPL-3.0; OkHttp 5.5.1) |
| Coil | 3.6.3 |
| compileSdk | 37 (CI provisions `platforms;android-37.0` via absolute-path sdkmanager) |
| minSdk | 34 (Wear OS 5+) |
| targetSdk | 36 |
| JVM target | 17 |
| Modules | `:app` (single module, `DEC-018`) |
| Source namespace | `com.example.jellywrist` |
| Published application ID | `com.leophir.jellywrist` (`DEC-019`) |
| Version | 1.0.0 / versionCode 1 (`DEC-019`) |
| Version catalog | `gradle/libs.versions.toml` — mandatory, never hardcode versions |

Every dependency and plugin version is declared in the version catalog; no build script hardcodes a version.

## Current architecture reality
- **Room database exists** — `JellyDatabase` (name `jellywrist.db`, version 2) defines six entities (`ServerEntity`, `AccountEntity`, `CollectionEntity`, `TrackEntity`, `CollectionTrackEntity`, `SyncLogEntity`) and six DAOs (`ServerDao`, `AccountDao`, `CollectionDao`, `TrackDao`, `CollectionTrackDao`, `SyncLogDao`). `exportSchema = true` writes JSON schemas under `app/schemas`, wired as androidTest assets for `MigrationTestHelper`; `MIGRATION_1_2` adds `collections.localOnly` for local collections (REQ-012 / DEC-009) [VERIFIED: `app/src/main/java/com/example/jellywrist/data/db/`, `app/schemas/`, `app/src/androidTest/.../MigrationTest.kt`].
- **Jellyfin network layer exists** — the official Jellyfin SDK behind `JellyfinBackend`; `ServerRepository` (UDP 7359 discovery, `GET /System/Info/Public` validation), `UrlNormalizer`, a TLS layer with opt-in certificate pinning (`CertificateFetcher`, `PinningTrustManager`, `PinRegistry`), and `JellyDataSource` adapting OkHttp 5 to Media3. No global TLS bypass [VERIFIED: `app/src/main/java/com/example/jellywrist/data/jellyfin/`, `app/src/main/java/com/example/jellywrist/data/net/`, DEC-006].
- **Authentication exists** — Quick Connect is the sole sign-in path (`DEC-010`): `AuthRepository` initiates a code, polls state (2 s cadence, 5 min budget, 20 s transport-failure grace), exchanges the approved secret for a token, and persists the session only in `EncryptedSharedPreferences` backed by the Android Keystore (`TokenStore.kt`). The token is never stored in Room or logged.
- **Sync, download, and playback exist** — `SyncEngine` runs the diff → budget → enqueue/remove/log pipeline over `SyncPlan`, `BudgetPlanner`, and `SyncStateReconciler`; `ReconWorker` and `SyncScheduler` schedule periodic passes (charging + unmetered constraints, configurable 6–168 h, default 24 h) and manual expedited passes with Horologist Wi-Fi acquisition and consent. `JellyDownloadService` extends Media3 `DownloadService` (`dataSync` foreground service, restarted when the app opens (GAP-014), Range-resumable downloads, PAUSED state, DEC-005). `JellyPlaybackService` is a Media3 `MediaSessionService` with a cache-only ExoPlayer (no streaming), audio offload, a Bluetooth speaker guard, and a persisted queue preserving `lastCollectionId` [VERIFIED: `app/src/main/java/com/example/jellywrist/sync/`, `download/`, `playback/`, `network/`].
- **Settings, licensing, and Wear extras exist** — DataStore-backed settings (quota, charging/unmetered constraints, periodicity, pinned certificate), sync log, open-source licenses screen (`SettingsLicensesScreen`), factory reset, and a "Resume playback" Tile [VERIFIED: `SettingsRepository.kt`, `SettingsLicensesScreen.kt`, `LocalDataReset.kt`, `JellyTile.kt`].
- **UI status** — the watch UI implements the Watch Launcher Hub redesign (**DEC-017**, 2026-12-15), designed independently of the unapproved `DEC-014` proposal (now superseded). All scrollable screens use `WatchScreenColumn` (`ScreenScaffold` `contentPadding` + `TransformingLazyColumn` with `key`/`contentType`), with `rotaryScrollEnabled = false` on `PlayerScreen` so rotary crown events adjust volume (`GAP-021`). The redesign also uses `@Immutable` UI state models, bounded list windows (`40` browse collections, `30` detail tracks, `15` active + `5` waiting/error sync rows, `10` random-mix previews, `10` sync log entries), `NowPlayingPill` on all drilldown screens plus notification/Tile deep links to `player`/`sync`, `ErrorMapper` classified errors, Coil `16 MiB` memory cache + `64 MiB` disk cache, and a `<= 200`-track random mix with selected-playlist budget priority in `SyncEngine` [VERIFIED: `specs/DECISION_LOG.md`, `app/src/main/java/com/example/jellywrist/ui/`, `sync/SyncEngine.kt`].

## Data ownership and lifecycle
- **Local Room database exists** (schema version 2) in app-private storage. No production data ships with the app; a first install starts empty [VERIFIED: `JellyDatabase.kt`, tree scan].
- **Jellyfin server is the authoritative source** for all library data (collections, tracks, metadata). The client is read-only with respect to server data; optional playback event reporting remains deferred (REQ-010), so the app uploads no playback or status data today [VERIFIED: PLAN.md §3, DEC-006, `SyncEngine.kt`].
- **Local schema lifecycle**: every future schema change ships a versioned `Migration` plus an instrumented migration test; destructive fallback is prohibited in release (DEC-009 / REQ-012). v1→v2 (`collections.localOnly`) is the only migration so far and is covered by `MigrationTest` [VERIFIED: `JellyDatabase.kt`, `MigrationTest.kt`].
- **Client storage**: downloaded audio lives in the app-private `filesDir` through the Media3 `SimpleCache`; tracks are addressed by database id rather than a file path. No storage permissions are requested [VERIFIED: DEC-006, `Entities.kt`, `AndroidManifest.xml`].
- **Credentials**: the access token exists only in `EncryptedSharedPreferences`/Keystore; the `accounts` table holds identity fields but no secrets [VERIFIED: `TokenStore.kt`, `Entities.kt`].

## Delivery and operations reality
- **DEC-017 review, 2026-12-15:** At source commit `c2ab7eb`, local `lintDebug`, `assembleDebug`, `testDebugUnitTest`, `assembleRelease`, and `:app:assembleDebugAndroidTest` passed (311 JVM tests, no failures or errors). On a physical Wear watch (API 36), the complete instrumented suite returned `OK (17 tests)` and a cold activity launch returned `Status: ok`. This does not establish signed-in navigation, notification/Tile deep links, crown ergonomics, or end-to-end downloads and offline playback. Review findings remain open in `07_KNOWN_GAPS.md`.
- **CI (REQ-011)**: GitHub Actions workflow `.github/workflows/android.yml` runs on pushes to `main` and on pull requests. It runs the public-hygiene scan, sets up Java 17 and Gradle, provisions and caches Android SDK `platforms;android-37.0` through the absolute-path `sdkmanager`, then runs `./gradlew lintDebug`, `./gradlew assembleDebug testDebugUnitTest`, `./gradlew assembleRelease bundleRelease`, and `./gradlew assembleSpeed` (the release build under its own application ID, for speed measurements). Only pushes to `main` upload the watch debug/release APK artifacts (`retention-days: 7`); pull requests run all build/test/lint steps without uploading APKs. Permissions are `contents: read`, actions are pinned to immutable SHAs, and concurrency groups cancel superseded PR runs only [VERIFIED: workflow file].
- **Test suites**: JVM unit suites in `:app` cover server discovery/normalization, auth and session cache, TLS certificate fetching/pinning + OkHttp hostname verification, `JellyDataSource` HTTP Range resume, sync plan/budget/engine/reconciler, download mapping/queue/resume, network policy, keep-on-watch, library repository, local data reset, Tile subtitle resolution, deep-link guard, and UI ViewModels. Instrumented suites cover the Room v1→v2 migration, `CollectionTrackDao.observeStateCounts()` SQL aggregation, the encrypted token store on the Android Keystore, and Wear Compose screen rendering [VERIFIED: `app/src/test`, `app/src/androidTest`].
- **First public release**: version `0.0.1` (versionCode 1), MIT licensed, from the single reviewed root commit. No signed release or store listing has been published [VERIFIED: module build files, `LICENSE`, `specs/09_PUBLIC_RELEASE_AUDIT.md`].
- **No crash reporting, analytics, or monitoring** is instrumented [VERIFIED: source tree scan].
- **GitHub Actions workflows**: `.github/workflows/android.yml` (Android CI) and `.github/workflows/claude.yml` (owner-approved Claude Code PR assistant workflow) [VERIFIED: `.github/workflows/` listing].
- **Verified commands** (from `AGENTS.md`, consistent with CI): `.\gradlew.bat assembleDebug`, `.\gradlew.bat testDebugUnitTest`, `.\gradlew.bat lint`, `.\gradlew.bat connectedDebugAndroidTest` (requires a Wear OS emulator or watch), `.\gradlew.bat installDebug`.

## Constraints
- **Watch standalone (DEC-018)** — single-module `:app` Wear OS watch app (`com.google.android.wearable.standalone=true`, `android.hardware.type.watch`, `minSdk = 34`); no phone companion app. REQ-001 [LOCKED].
- **English documentation convention** — specs, PLAN.md, CHANGELOG.md, and KDoc are written in English; code identifiers are English. `AGENTS.md` [VERIFIED: `AGENTS.md`].
- **Version catalog rule** — all dependency/plugin versions live in `gradle/libs.versions.toml`; hardcoding versions in build scripts is forbidden. `AGENTS.md` [VERIFIED: `gradle/libs.versions.toml` usage].
- **compileSdk 37 CI gotcha** — CI must provision `platforms;android-37.0` via absolute-path sdkmanager because that SDK package is not preinstalled on GitHub runners. `AGENTS.md` [VERIFIED: workflow file].
- **Wear OS 5+ watch** (`minSdk = 34`, single `:app` module) [VERIFIED: `app/build.gradle.kts`].
- **Hilt DI** — mandatory; no manual service locators or other DI frameworks. DEC-006 [LOCKED].
- **No transcoding in v1** — unsupported codecs detected and flagged, not transcoded. DEC-004 [LOCKED].
- **Room migration discipline** — versioned migrations with instrumented tests; no destructive fallback in release. DEC-009 / REQ-012 [LOCKED].
- **Public repository hygiene** — tracked content can become public: reserved example hosts only, no secrets, no local agent artifacts, and `scripts/check-public-hygiene.sh` runs in CI. `AGENTS.md` [VERIFIED: workflow file].

## Behaviour or assets that must not be damaged
- **Room schema and migrations** — the exported schemas, `JellyDatabase` version 2, and `MIGRATION_1_2` must not be lost or regressed; migration tests read the exported JSON [VERIFIED: `JellyDatabase.kt`, `app/schemas/`, REQ-012].
- **Stable identifiers** — the Play Store `applicationId` `com.leophir.jellywrist` (`DEC-019`), Room database name `jellywrist.db`, encrypted preferences `jellywrist_auth.xml`, DataStore names, and WorkManager tags (`DEC-016`) are compatibility identifiers for the `1.0.0` release line.
- **Encrypted token handling** — no secret may reach Room, plain preferences, or logs (REQ-005) [VERIFIED: `TokenStore.kt`].
- **Sync refcount and purge semantics** — a track may only be deleted when it belongs to no pinned collection, and local-only collections reconcile by identity (REQ-006) [VERIFIED: `CollectionTrackDao.orphanTrackIds`, `SyncEngine.kt`].
- **PLAN.md** — the unified architecture plan remains the detailed design reference; decisions lifted from it into `DECISION_LOG.md` are preserved there [VERIFIED: `AGENTS.md`].
- **Repository contract** — `AGENTS.md` is the sole auto-discovered agent contract; `docs/claude-code-reference.md` preserves tool-specific build and Wear OS guidance [VERIFIED: tree listing].
- **CI workflow** — must remain functional and green; any phase plan must keep CI green (REQ-011) [VERIFIED: workflow file].

## Non-goals
From PLAN.md §1.3 ("out of scope v1"):
- Live streaming (no server-side transcoding pipeline) [VERIFIED: PLAN.md §1.3, DEC-004].
- Phone companion app: retired by `DEC-018` (watch remains 100% standalone).
- Multi-user / multi-server profiles in v1 (single server/account) [VERIFIED: PLAN.md §1.3].
- Video playback on the watch [VERIFIED: PLAN.md §1.3].

From EXPLICIT_NON_GOALS — confirmed 2026-08-07 by Q-004=A as generic exclusions (DEC-008); PLAN.md §1.3 remains the operative non-goal list:
- Billing [VERIFIED: run configuration — though no billing ever existed in this repo].
- Admin tools [VERIFIED: run configuration].
- Queue replacement [VERIFIED: run configuration].

## Existing risks
From PLAN.md §9 and repo evidence:

| Risk | Source | Impact |
|---|---|---|
| **Foreground Service (FGS) 6-hour cap** (Android 15+) | PLAN.md §9, DEC-005 | Implemented: the download service restarts when the app is next opened (Media3 ignores its scheduler on Android 12+, GAP-014), a truncated pass ends `PAUSED`, and downloads resume by HTTP Range. Physical-device verification of the cap itself remains outstanding. |
| **Storage pressure on 8–32 GB shared storage** | PLAN.md §9, REQ-008 | `BudgetPlanner` + `DeviceStorage` + the user quota cap usage before enqueue; constrained-device behaviour is unit-tested, not device-verified. |
| **Wi-Fi acquisition on Wear OS** | PLAN.md §9, REQ-007 | Implemented via Horologist network-awareness plus consent prompts; availability still varies by watch model. |
| **Room migration discipline** | DEC-009, REQ-012 | Schema v2 and the v1→v2 migration exist and are tested; every future schema change must ship a versioned `Migration` with an instrumented test. |
| **Lite flavor scope undefined** | GAP-007 | A reduced-feature "lite" build flavor is locked (DEC-007) but its cut list and mechanism (Q-006) are unspecified; blocks lite work only. |

## Open questions
See the Human decision queue in [`00_PROJECT_INTAKE.md`](00_PROJECT_INTAKE.md) for full question text and options.

Answered 2026-08-07: **Q-001**=A (template artifact; goal = PLAN.md roadmap → DEC-008) · **Q-002**=B (lite = separate reduced-feature build flavor → DEC-007 LOCKED) · **Q-003**=C (Room-migration discipline → DEC-009 / REQ-012) · **Q-004**=A (generic exclusions confirmed → DEC-008) · **Q-005**=A (the approved pull was executed in the pre-release checkout; the public repository is created from one reviewed root commit, so that history is not published).

Still open:
- **Q-006**: Which capabilities are excluded from the lite flavor, and how is it delivered (footprint-only, reduced feature set, or other)? Blocks lite-flavor work only (GAP-007).

Additional open items from PLAN.md §12 (product questions not yet asked in the batch):
- Final app name and icon — settled by DEC-012 (JellyWrist; Orbit Pulse mark) [VERIFIED: `specs/DECISION_LOG.md`, `docs/brand/`].
- Default sync periodicity — implemented as a user setting (6–168 h, default 24 h); the product default has not been separately approved [VERIFIED: `SettingsRepository.kt`, `SyncScheduler.kt`].
- Collection pin limit / UX for large libraries on small screens — large-library UX is mitigated by `DEC-017` (segmented `BrowseScreen`, bounded display windows `40`/`30`/`15`/`10`, and `RANDOM_MAX_COUNT = 200`); whether to enforce an explicit collection pin count cap remains open (`GAP-005`) [VERIFIED: source tree scan, `specs/DECISION_LOG.md`].

## Sources used
| Source | Sections consulted | Role |
|---|---|---|
| PLAN.md ("unified plan") | §1 (vision/scope), §3 (Jellyfin integration), §4 (sync engine), §5 (playback), §7 (Room model), §8 (milestones), §9 (risks), §12 (open questions) | Primary architecture and roadmap reference |
| `AGENTS.md` | Full file | Repository contract, conventions, commands, hygiene rules |
| `docs/claude-code-reference.md` | Full file | Tool-specific build and Wear OS guidance |
| `specs/DECISION_LOG.md` | Full file | Settled decisions and DEC-014 status |
| `specs/07_KNOWN_GAPS.md` | GAP-005, GAP-007, ASM-002 entries | Open gaps and assumptions |
| `specs/09_PUBLIC_RELEASE_AUDIT.md` | Full file | Publication model and release state |
| `gradle/libs.versions.toml` | Full file | Stack version evidence |
| `settings.gradle.kts`, `app/build.gradle.kts`, `core/build.gradle.kts`, `mobile/build.gradle.kts` | Full files | Modules, SDK targets, application IDs, version |
| `app/src/main/java/`, `core/src/main/java/`, `mobile/src/main/java/` | Full scan | Current implementation inventory |
| `app/src/test/`, `core/src/test/`, `mobile/src/test/`, `app/src/androidTest/` | Full scan | Test-suite inventory |
| `app/schemas/` | Exported schema v2 | Room schema evidence |
| `.github/workflows/android.yml` | Full file | CI pipeline evidence |
| `LICENSE` | Full file | MIT license and copyright |
| `README.md` | Status and module sections | Product status and module summary |
