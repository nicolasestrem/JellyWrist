# Known Gaps

> Removing an entry requires evidence or a recorded decision, not optimism.

## Open gaps

### GAP-005 — Collection pin limit remains open (large-library UX mitigated)
- Type: product uncertainty
- Description: Large-library UX on small Wear OS screens is substantially mitigated by `DEC-017`
  (segmented `BrowseScreen` with no flat Songs dump, bounded display windows of `40` collections /
  `30` detail tracks / `15` active sync tracks / `10` random-mix previews, and `RANDOM_MAX_COUNT = 200`
  with selected-playlist budget priority). Whether to enforce an explicit maximum number of pinned
  collections (beyond the user-configured storage quota) remains open. Two items originally listed
  here were settled earlier: the final app name/icon by DEC-012, and default sync periodicity as a
  user setting (6–168 h, default 24 h).
- Evidence/sources: PLAN.md §12; DEC-012; DEC-017; `BrowseViewModel.kt`, `CollectionDetailViewModel.kt`,
  `SyncViewModel.kt`, `RandomMixViewModel.kt`, `LibraryRepository.kt`, `SettingsRepository.kt`,
  `SyncScheduler.kt` [VERIFIED].
- Why it matters: An explicit pin cap would bound total metadata sync work per pass; storage
  usage itself is already bounded by the user quota (`BudgetPlanner`) and the `<= 200` random-mix cap.
- Work blocked: Later product polish only.
- Resolution needed: Human product decision in a future milestone (whether a hard pin-count cap is
  wanted beyond quota).
- Owner: nicolasestrem
- Status: OPEN — large-library UX mitigated (DEC-017); explicit pin limit open.

### GAP-007 — Lite flavor feature set and mechanism undefined
- Type: product ambiguity
- Description: Q-002=B established that a separate reduced-feature "lite" build flavor will exist and be tested on a physical Pixel Watch (DEC-007 LOCKED). The specific capabilities excluded from the lite flavor and the delivery mechanism (productFlavor vs buildType) are undefined.
- Evidence/sources: Q-002=B, 2026-08-07; DEC-007.
- Why it matters: Blocks lite-flavor design and implementation. Does NOT block Phase 1 (Quick Connect auth ships in all flavors).
- Work blocked: Lite-variant design, build configuration, footprint requirements.
- Resolution needed: Human answer to Q-006.
- Owner: nicolasestrem
- Status: OPEN
- Resolution reference: Q-006

### GAP-014 — A background sync pass cannot start the download foreground service
- Type: platform constraint (documented, mitigated)
- Description: Android 12+ forbids a foreground-service start from a process that is not
  visible. `ReconWorker` runs as background work, so the periodic pass can register downloads
  in the Media3 index but frequently cannot start `JellyDownloadService` to move them. Media3
  has the same limit: `DownloadManagerHelper.restartService()` catches the
  `IllegalStateException` and logs it.
- Evidence/sources: `androidx.media3.exoplayer.offline.DownloadService` (1.7.1) sources, the
  `restartService()` catch blocks; the 2026-09-03 sync fix pass.
- Why it matters: DEC-005's hybrid WorkManager + foreground-service model depends on the
  service actually running. Bytes only move while it does.
- Mitigation in place: the enqueue itself is durable and never fails for this reason;
  `MainActivity.onStart` starts the service for any pending download the moment the user opens
  the app; charging dips under 30 s no longer stop a running service (`withUndockGrace`); and
  `ForegroundStartGate` skips the start that Android 15+ turns into a crash after a restart.
- Correction (2026-12-22): this entry used to count `JellyDownloadService.getScheduler()` as a
  mitigation. Media3 1.7.1 never calls it on Android 12+ (`DownloadService.onCreate` passes a
  `null` scheduler), so it has no effect at `minSdk` 34.
- Residual risk: after a real undock and redock, a watch restart, the 6-hour cap or a periodic
  pass, nothing restarts the service until the app is next opened. Without it, downloads only
  progress while Android keeps the process running. Needs measurement over a
  real overnight cycle before deciding whether the worker should hold its own `dataSync`
  foreground service.
- Owner: nicolasestrem
- Status: OPEN — mitigated, needs an overnight measurement.

### GAP-023 — Network state can stay "metered" after Android unblocks the app
- Type: defect (cause read in source, minor)
- Description: Horologist 0.7.15's `NetworkRepositoryImpl` reads `activeNetwork`, which is `null`
  while Android blocks the app's network, and does not override `onBlockedStatusChanged`. When
  the block ends with the network unchanged, nothing refreshes the state, so `NetworkAwareness`
  keeps `unmetered=false` until the next network event or restart.
- Evidence/sources: on-device test of 2026-12-22 using a per-app network block; Horologist
  0.7.15 source.
- Why it matters: automatic downloads would wait although Wi-Fi is up. An ordinary Wi-Fi drop
  does send further events, so it should recover; that is not verified on a watch.
- Owner: nicolasestrem
- Status: OPEN — check with a real Wi-Fi drop before changing the network observer.

### GAP-024 — Loading a large library is not measured on a watch
- Type: verification gap
- Description: Measured on a physical watch on 2026-12-23, before the speed fixes, with a debug
  build not compiled ahead of time: 40 of 64 frames janky while scrolling the library (50th
  percentile 113 ms, 90th 300 ms, 99th 850 ms), cold start 2.3 to 2.6 s, and the TLS setup of the
  network client blocking the main thread for 919 ms in one run and 116 ms in another. No network
  access on the main thread was logged in that run; disk reads inside the SDK's request were.
  Repeated on 2026-12-24 with the fixes, same kind of build: no main-thread violation left and no
  long freeze, but cold start still 2.3 to 2.4 s, and two scrolling runs too far apart to compare
  (29% of 120 frames janky, then 86% of 49).
  On 2026-12-24 the `speed` build with the round screens (DEC-022) started cold in about 0.5 s
  (`am start -W`, 5 runs per state) and scrolled the library with 0.5 to 2.5% janky frames (3 runs of
  swipes per state):

  | Compiled as | Cold start (ms) | Fully drawn (ms) | Janky frames |
  | --- | --- | --- | --- |
  | installed (`verify`) | 497 to 625 | 950 to 1055 | 1.02 to 2.46% |
  | `speed-profile` | 446 to 575 | 776 to 937 | 0.51 to 1.05% |
  | `speed` | 568 to 638 | 959 to 1098 | 0.51 to 1.06% |

  Compiling all the code (`speed`) is no faster than `speed-profile`, so these runs give no reason to
  add a baseline profile. The debug runs also had the old design, so the gain has no single cause.
- Evidence/sources: `dumpsys gfxinfo` over 7 swipes, `am start -W`, StrictMode logs.
- Why it matters: only one library was measured. A refresh of a much larger one is where slow lists
  would show again.
- Work blocked: Nothing.
- Resolution needed: Load a large library over plain HTTP with the `speed` build (README), sign-in
  included, and scroll during the refresh.
- Owner: nicolasestrem
- Status: OPEN — needs a device pass.

### GAP-015 — The watch's end-to-end download path is unverified on device
- Type: verification gap
- Description: The 2026-09-03 fixes are covered by the JVM unit suite and were smoke-tested on
  the test watch (clean launch, no crash, correct network-policy decisions). The full
  path — pin a collection, watch bytes land in `filesDir/media_downloads`, play offline — could
  not be exercised because the watch is signed out: on the pre-cutover install,
  `shared_prefs/jellywatch_auth.xml` held only its two Tink keysets and no session, and
  `databases/` contained no `jellywatch.db`. Current builds use the `jellywrist` identifiers
  (DEC-016), so this evidence describes the earlier package.
- Evidence/sources: pre-cutover `adb run-as com.example.jellywatch` listings of `shared_prefs`,
  `databases` and `files/media_downloads`, 2026-09-03.
- Work blocked: The on-device acceptance run.
- Resolution: On a physical watch, Quick Connect sign-in, pinning, download and offline playback
  over Bluetooth passed on a 1.0.0 debug build (2026-12-22). Sign-in, a playlist download and the
  player worked again on the `speed` build, which is the release build (2026-12-24).
- Owner: nicolasestrem
- Status: RESOLVED 2026-12-24.

### GAP-017 — A watch lost its session with no recorded cause
- Type: correctness/observability defect
- Description: The test watch was authenticated (screenshots show a populated
  library) and was later found signed out, with the pre-cutover
  `shared_prefs/jellywatch_auth.xml` holding only its two Tink keysets and no `jellywatch.db`
  in `databases/` at all. Only two code paths
  clear the session — the Settings sign-out button and `LocalDataReset.factoryReset()`, which
  only that button calls — so the likeliest explanation is `EncryptedTokenStore`'s
  unreadable-store recovery firing, which deletes the preferences and the app's Keystore
  master key. Both outcomes leave an identical keysets-only file, and neither logged anything,
  so the two cannot be told apart after the fact.
- Evidence/sources: pre-cutover `adb run-as com.example.jellywatch` listings of `shared_prefs`,
  `databases`, `files/media_downloads`; `TokenStore.load`/`resetUnreadableStore`; call-site
  survey of `clear()`/`factoryReset()`/`signOut()` [VERIFIED 2026-09-03].
- Why it matters: a silently destroyed session presents exactly as the reported bug. Sync and
  downloads both return early without one, so the watch looks configured and simply stops.
- Work blocked: nothing. Diagnosis of any recurrence.
- Resolution needed: the logging added in this pass (tag `JellyAuth`) names the cause the next
  time it happens. Until an occurrence is captured, the trigger — Keystore invalidation after
  a credential change, a system update, or a restore onto a device without the key — is
  unproven, and no fix should be guessed at.
- Owner: nicolasestrem
- Status: OPEN — instrumented, awaiting a captured occurrence.

### GAP-018 — Failed random-mix refresh still launches the previous mix's sync
- Type: correctness defect
- Description: When a random-mix refresh fails, the coordinator still launches a sync for the
  prior mix, so a stale mix can be synced even though the refresh the user asked for never
  happened.
- Evidence/sources: Review pass 2026-12-15 @ head `c2ab7eb` [REVIEW — static finding, not yet
  covered by a failing test].
- Why it matters: The watch downloads and stores tracks the user no longer asked for, and the
  queued sync is indistinguishable from a wanted one.
- Work blocked: Nothing.
- Status: RESOLVED in `43e57db` — failed and empty draws do not schedule sync; coordinator and ViewModel regression tests pass.

### GAP-019 — `NowPlayingPill` icon has a misleading accessibility description
- Type: accessibility defect
- Description: The pill's icon is described as Play or Pause, but the control opens the player
  instead of toggling playback, so screen-reader users get a misleading action cue.
- Evidence/sources: Review pass 2026-12-15 @ head `c2ab7eb` [REVIEW].
- Why it matters: Small fix, but user-facing accessibility on a pervasive control.
- Work blocked: Nothing.
- Resolution: The button announces its navigation action and the icon is decorative; two instrumented tests passed on a physical watch.
- Owner: nicolasestrem
- Status: RESOLVED in `43e57db`.

### GAP-022 — DEC-017 on-device acceptance is only partially verified
- Type: verification gap
- Description: Evidence from a physical Wear OS device (API 36): all 17 instrumented tests
  passed and cold start succeeded [VERIFIED 2026-12-15 @ head `c2ab7eb`]. Still unverified on
  device: the signed-in deep links (`sessionActivity`, download notification, tile), the
  signed-in end-to-end playback/download path (see GAP-015), and a visual/crown inspection of
  the redesigned screens (crown volume, `NowPlayingPill`, empty state).
- Evidence/sources: Instrumented-test run (17/17) and cold start on a physical device, API 36
  [VERIFIED]. Signed-in passes of 2026-12-23 and 2026-12-24 covered playback and download, opening
  the player from the watch face icon, the now-playing pill, the empty state, crown scrolling, crown
  volume and the signed-out tile. At the largest system font size, nothing overlapped on Home, Library,
  an album, a playlist, the player, the random mix, Settings and Sync (2026-12-24). In the random mix,
  the round edge partly hides the "200" choice at that size until the list is scrolled. The sign-in
  screens were not checked at that size.
- Work blocked: Nothing.
- Resolution needed: Open the app from the signed-in tile and from the download notification, and
  check the sign-in screens at the largest system font size.
- Owner: nicolasestrem
- Status: OPEN — small remainder of the device pass.

## Deferred items

### REQ-010 — Playback reporting (M5+)
- Description: Offline playback events queued in Room `PlaybackReport`, replayed to server on next sync. Deferred to M5+ per the requirement catalogue.
- Evidence/sources: REQ-010 in `03_MASTER_PRODUCTION_SPEC.md`; PLAN.md sync engine design.
- Status: DEFERRED

### PLAN.md §12 open product questions
- Description: Final app name/icon, default sync periodicity, and other product-level decisions listed in PLAN.md §12 are intentionally deferred beyond the current bootstrap and M1 phase.
- Evidence/sources: PLAN.md §12 [VERIFIED].
- Status: DEFERRED

## Current assumptions

### ASM-002 — Google Pixel Watch can run existing app unmodified for testing
- Assumption: A Google Pixel Watch running Wear OS 5+ (minSdk 34 satisfied) can run the existing app unmodified; "testing on Pixel Watch" alone requires no code change.
- Reason: The app targets Wear OS 5+ (minSdk 34) and uses standard Wear OS APIs (Horologist, wear-compose-material3). A Pixel Watch (gen 2 or later) runs Wear OS 4+/5+.
- Affected areas: DEC-007 (lite testing proposal), GAP-002 resolution path.
- Risk if false: Device-specific compatibility issues could require a device-specific implementation phase before meaningful testing.
- Confirmation method: `installDebug` on the test watch once available.
- Expiry condition: Successful device install or Q-002 answer ruling out bare-device testing.
- 2026-08-07 update: Now applies to the lite flavor per DEC-007 (LOCKED via Q-002=B). Confirmation method unchanged: `installDebug` on the test watch.

## Recently resolved

### GAP-016 — Companion discovery is verified only on its failure paths
- Status: **RESOLVED (RETIRED BY REMOVAL)**
- Resolution: Closed by `DEC-018` (2026-12-18), which completely removed the `:mobile` phone companion app, Wearable Data Layer transport, and `keep.xml` capability resources.
- Date resolved: 2026-12-18

### GAP-020 — Pin runs before the consent check (pre-existing; conflicts DEC-017)
- Status: **RESOLVED**
- Resolution: `CollectionDetailViewModel.togglePinned()` now passes `libraryRepository.setPinned(collectionId, true)` inside `KeepOnWatchCoordinator.request { ... }`, so dismissing consent leaves Room untouched; unpinning also schedules `syncControl.scheduleAutomaticOneShot()` for symmetric orphan purge. Covered by `CollectionDetailViewModelTest`.
- Date resolved: 2026-12-18

### GAP-021 — `PlayerScreen` uses `verticalScroll`, conflicting with DEC-017 scrollable discipline
- Status: **RESOLVED**
- Resolution: `PlayerScreen` now uses `WatchScreenColumn(rotaryScrollEnabled = false)` (`ScreenScaffold` + `TransformingLazyColumn`) for both active playback and the empty state, keeping `TimeText` and bezel padding aligned with `DEC-017` while routing rotary crown input exclusively to system volume.
- Date resolved: 2026-12-18

### GAP-001 — PROJECT_GOAL text is workflow-example boilerplate
- Type: scope ambiguity
- Description: The stated PROJECT_GOAL ("Add resumable imports without breaking the current upload and history flows") matches verbatim the intake workflow's §14 example invocation (lines ~1220-1229). The repository has no import, upload, or history flows — it is a Wear OS Jellyfin offline-music-sync app at early milestone M0/M1. A charitable mapping exists ("resumable imports" ≈ Range-resumable track downloads from Jellyfin, settled as DEC-003), but choosing it is a consequential decision.
- Evidence/sources: The intake workflow's §14 example text; repository inventory (no import/upload/history code exists).
- Why it matters: Blocks approval of `02_STRATEGIC_PLAN.md` scope and `04_EXECUTION_PLAN.md` phase selection. The entire strategic direction depends on whether we continue the PLAN.md roadmap or pivot.
- Work blocked: Strategy approval, execution plan approval, any phase start.
- Resolution needed: Human answer to Q-001. A charitable mapping (continue PLAN.md roadmap) is proposed but not assumed.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution reference: Q-001=A
- Resolution: Q-001=A — template artifact; authoritative goal = continue PLAN.md roadmap. See **DEC-008**.
- Date resolved: 2026-08-07

### GAP-002 — "Lite version on Google Pixel Watch" undefined
- Type: product ambiguity
- Description: Human statement during this bootstrap run: "Another change in the plan; the app will be tested in a lite version on a Google Pixel Watch too." The meaning of "lite" is unresolved — it could mean a physical test device for the normal debug build, a separate reduced-feature build flavor, or footprint/performance constraints to encode as requirements.
- Evidence/sources: Human chat statement, 2026-08-07.
- Why it matters: Blocks any lite-variant work; may affect requirements, build configuration, and testing strategy if it means more than just a test device.
- Work blocked: Lite-variant design, build flavors, footprint requirements.
- Resolution needed: Human answer to Q-002.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution reference: Q-002=B
- Resolution: Q-002=B — a separate reduced-feature build flavor; the meaning of "lite" is now settled. The remaining unknown is the feature set/mechanism, tracked as **GAP-007** (non-blocking, resolution via Q-006). See **DEC-007**.
- Date resolved: 2026-08-07

### GAP-003 — KNOWN_CONSTRAINTS "existing production data must remain readable" has no referent
- Type: constraint ambiguity
- Description: The KNOWN_CONSTRAINTS text includes "Existing production data must remain readable," but no production data exists — there is no Room database, no deployed app, no user data. This may be a template artifact, or it may mean the client must never mutate Jellyfin server-side data (read-only client), or that future Room schema changes must always ship migrations.
- Evidence/sources: Repository inventory — no Room DB, no production deployment, no user data [VERIFIED].
- Why it matters: Could become a requirement (server-side data integrity guarantee or migration discipline) once clarified.
- Work blocked: Nothing now; B/C options in Q-003 would become REQs.
- Resolution needed: Human answer to Q-003.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution reference: Q-003=C
- Resolution: Q-003=C — every Room schema change ships a versioned Migration with instrumented test; destructive fallback prohibited in release builds. See **DEC-009** / **REQ-012**.
- Date resolved: 2026-08-07

### GAP-004 — Local main was 1 commit behind origin/main
- Type: repository state
- Description: The local checkout was one commit behind `origin/main`; the merged M1 task 2 work (Jellyfin SDK dependency, `UrlNormalizer`, `ServerRepository` with discovery and validation, MockWebServer tests) was absent from the local checkout.
- Evidence/sources: `git log` [VERIFIED]; upstream merge of that work.
- Why it matters: Specs are written against the local checkout state. Any implementation phase must start from a checkout that includes that work.
- Work blocked: Implementation start only.
- Resolution needed: `git pull` main when the human permits (bootstrap must not mutate git state).
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution reference: Q-005=A
- Resolution: `git pull` executed; local main fast-forwarded to the `origin/main` tip. No spec divergence.
- Date resolved: 2026-08-07

### GAP-006 — EXPLICIT_NON_GOALS name features that never existed here
- Type: constraint ambiguity
- Description: The EXPLICIT_NON_GOALS ("Billing, admin tools, queue replacement") are generic exclusions naming features that have never existed in this repository. They appear to be template artifacts. The operative non-goal list is PLAN.md §1.3 ("out of scope v1").
- Evidence/sources: Repository inventory — no billing, admin, or queue code exists [VERIFIED]; PLAN.md §1.3 [VERIFIED].
- Why it matters: Could confuse agents into treating these as project-specific exclusions rather than template noise.
- Work blocked: Nothing now.
- Resolution needed: Human answer to Q-004 to confirm these are generic exclusions.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution reference: Q-004=A
- Resolution: Q-004=A — billing/admin tools/queue replacement are generic exclusions; PLAN.md §1.3 is the operative non-goal list. See **DEC-008**.
- Date resolved: 2026-08-07

### GAP-008 — Launch crash: background `startService` blocked (NetworkAwareness → DownloadService)
- Status: **RESOLVED**
- Resolution: `Media3TrackDownloader.pauseAll()`/`resumeAll()` now wrap the Media3 `sendPauseDownloads`/`sendResumeDownloads` intents in `runCatching`, so a background service-start refusal (Android 12+ `BackgroundServiceStartNotAllowedException`) during `NetworkAwareness`'s first cold-launch emission no longer crashes the process before the first frame. State is reconciled by the WorkManager scheduler once the app is foreground.
- Date resolved: 2026-08-11

### GAP-009 — `./gradlew lint` is red on pre-existing issues (never run in CI)
- Status: **RESOLVED**
- Resolution: Lint hygiene pass: real fixes (`Uri.parse`→`toUri()`, track-count strings→`<plurals>` FR/EN, `taskAffinity` for WearRecents), site-local suppression of the intentional synchronous token write (`ApplySharedPref`/`UseKtx` on `EncryptedTokenStore`), and `app/lint.xml` downgrading the deliberate-architecture findings (`CustomX509TrustManager`, `TrustAllX509TrustManager`, `InsecureBaseConfiguration`, `ExportedService`) to informational with documented rationale. Advisory version-checks disabled in `app/build.gradle.kts`. `lintDebug` now passes with 0 errors/0 warnings and runs in CI.
- Date resolved: 2026-08-11

### GAP-010 — Periodic sync stays off after a factory reset followed by companion provisioning
- Type: correctness defect (silent)
- Description: `LocalDataReset.factoryReset()` calls `SyncScheduler.cancelAll()` and deliberately never re-arms — a signed-out watch must have nothing scheduled. A `SETUP` arriving afterwards then runs with `currentSession() == null`, so `reconfiguring` is false and `ServerDataReset.clearServerData()` is skipped — and that is the only call on this path that reaches `schedulePeriodic()`. The watch ends up fully provisioned (server, user, storage all shown) and silently never syncs on its own until the next process start or settings change. The mirror case on the watch's own re-onboarding after sign-out (`OnboardingViewModel.applyResult`) re-arms nothing either.
- Evidence/sources: `LocalDataReset.kt` (`factoryReset`, `clearServerData`, `purge`); `CompanionSetupCoordinator.runSetup` (`reconfiguring` branch); `schedulePeriodic()` call sites — `LocalDataReset.clearServerData`, `JellyWristApp`, `SettingsViewModel` (settings changes) and nowhere else. Raised during an earlier review pass on the companion setup path; pre-existing, but the setup lock added in that pass makes the queued-`SETUP` path take it deterministically rather than occasionally.
- Why it matters: Same silent symptom as the re-arming bug fixed in an earlier review pass, on the two remaining paths. The user sees a healthy, configured watch that quietly stops syncing.
- Work blocked: Nothing — the watch syncs correctly on every other path, and a manual sync or any settings change restores it.
- Resolution needed: A scheduling port injectable into `CompanionSetupCoordinator` (`SyncScheduler` needs WorkManager and an Android `Context`, so it cannot be constructed in the JVM tests — this needs the same `fun interface` treatment as `ServerDataReset`), plus a re-arm on the watch's own onboarding success. Both paths in one dedicated pass.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution: 2026-09-01 hardening pass. Both paths fixed exactly as described: a new `PeriodicSyncArmer` `fun interface` port (bound to `SyncScheduler::schedulePeriodic` in `ResetModule`) is armed unconditionally in `CompanionSetupCoordinator`'s post-authentication `NonCancellable` block, and `OnboardingViewModel.applyResult` arms it on the watch's own authentication success. JVM-covered by `CompanionSetupCoordinatorTest` (fresh-setup arm, failed-setup no-arm) and `OnboardingViewModelTest` (watch-local re-arm).
- Date resolved: 2026-09-01

### GAP-011 — `appScope` has no `CoroutineExceptionHandler`; three companion handlers are unguarded
- Type: robustness defect (process kill)
- Description: `provideAppScope` supplies a bare `CoroutineScope(SupervisorJob() + Dispatchers.Default)` on both the watch and the phone. `CompanionListenerService.onMessageReceived` launches four handlers on it; an earlier review pass hardened only `handleSetup`. `handlePin` (network `setPinned`, WorkManager `scheduleAutomaticOneShot`), `handleSyncNow` (`syncNow`) and `sendStatus` (Room, DataStore, `usedBytes`) remain bare, so a failure in any of them kills the watch process by exactly the mechanism that pass documented for the Quick Connect poll. `viewModelScope` has no handler either.
- Evidence/sources: `di/NetworkAwarenessModule.kt` (`provideAppScope`) and the phone's `MobileModule` equivalent; `CompanionListenerService.onMessageReceived` and its four handlers. `WatchSetupController` already documents this hazard verbatim for the phone side. Raised during a later review pass on the companion command path.
- Why it matters: A phone command that fails — an unreachable server during a pin, a WorkManager error during a sync request — takes down the watch app instead of reporting.
- Work blocked: Nothing.
- Resolution needed: A logging `CoroutineExceptionHandler` in both `provideAppScope` factories, keeping the local catches where a user-visible state must still be produced. This changes global crash behaviour, so it wants its own review rather than riding along with a fix pass.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution: 2026-09-01 hardening pass. Both `provideAppScope` factories now carry a logging `CoroutineExceptionHandler` (last line of defense), and the three bare handlers moved into `CompanionCommandHandler` — extracted from `CompanionListenerService`, serialized under one mutex, each command wrapped so an unexpected failure replies `WireAck(false, INTERNAL)` instead of escaping. JVM-covered by `CompanionCommandHandlerTest`.
- Date resolved: 2026-09-01

### GAP-012 — Public release license is not selected
- Type: publication/legal blocker
- Description: The repository has no license. Public visibility alone does not grant rights
  to copy, modify, or redistribute the source.
- Work blocked: Describing the project as open source and accepting reusable third-party
  contributions under known terms.
- Resolution needed: The owner selects a license after considering application, dependency,
  and brand-asset goals; add the license and contribution terms before the beta is advertised
  as open source.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution: MIT LICENSE added for 0.0.1, Copyright (c) 2026 nicolasestrem. See **DEC-015**.
- Date resolved: 2026-11-20

### GAP-013 — Existing Git history is not approved for publication
- Type: privacy/release blocker
- Description: Historical commits contain private operational identifiers even though the
  current tree has been sanitized. Deleting text in a later commit does not remove old blobs.
- Work blocked: Pushing, mirroring, importing, or forking this repository into a public host.
- Resolution needed: Initialize the public repository from the reviewed sanitized tree as a
  new root commit, then run current-tree and full-history scanning on that new repository.
- Owner: nicolasestrem
- Status: **RESOLVED**
- Resolution: The 0.0.1 public repository is created from one reviewed root commit and the old
  history is deleted and not published. See **DEC-015**.
- Date resolved: 2026-11-20

### ASM-001 — PLAN.md authoritative roadmap (retired assumption)
- Status: **RESOLVED**
- Resolution: Q-001=A confirmed PLAN.md is the authoritative roadmap. Assumption retired — promoted to verified fact. See **DEC-008**.
- Date resolved: 2026-08-07
