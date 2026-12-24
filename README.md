# JellyWrist

Standalone **Wear OS** app that syncs music from a **Jellyfin** server to an Android watch, then plays it **100% offline** over Bluetooth headphones, without a phone.

**JellyWrist: Offline Jellyfin music for Wear OS.**

The Orbit Pulse brand combines a sync loop, an audio waveform, and a watch crown. The Android icons, favicons, and social visuals are collected in [docs/brand](docs/brand/README.md).

The Play Store Android application ID is `com.leophir.jellywrist` (source namespace `com.example.jellywrist`).

The product and technical details live in the [unified design plan](PLAN.md) and `/specs`.

## Status

**`1.0.0`** prepares JellyWrist for public open-source and Google Play Store Wear OS release as a single-module (`:app`) standalone watch application (`minSdk 34`, Wear OS 5+). JellyWrist is an independent project, not affiliated with or endorsed by the Jellyfin project.

## Build and verify

Prerequisites: JDK 17 and an Android SDK with `platforms;android-37.0`. Create a gitignored
local file `local.properties` containing `sdk.dir=<path-to-the-SDK>`, then run:

```bash
./scripts/check-public-hygiene.sh
./gradlew lintDebug
./gradlew testDebugUnitTest
./gradlew assembleDebug assembleRelease bundleRelease
```

Instrumented tests (`./gradlew connectedDebugAndroidTest`) require a watch or a Wear OS emulator.
Release APKs and Play App Bundles (`.aab`) are only signed when a local, never-committed
`keystore.properties` signing configuration is provided. The Google Play listing, form answers and
release steps are in [docs/store](docs/store/README.md).

### Measuring speed on a watch

Debug builds run uncompiled and are much slower than what users get. `./gradlew installSpeed` installs
the release build under its own application ID (`com.leophir.jellywrist.speed`), beside the everyday app
and without touching its data. It needs its own sign-in. Start it once, then compile it:

```bash
adb shell cmd package compile -m speed-profile -f com.leophir.jellywrist.speed   # as after a Play install
adb shell cmd package compile -m speed -f com.leophir.jellywrist.speed           # everything compiled
```

### Continuous integration

Android CI first runs the public-hygiene scan, then `lintDebug`,
`assembleDebug testDebugUnitTest`, `assembleRelease bundleRelease`, `assembleSpeed`, and
`scripts/check-release-bundle.sh` (64-bit and 16 KB page support of native libraries) on pull requests
and pushes to `main`.
Only pushes to `main` upload the watch debug and release APKs, retained for seven days. Pull
requests build and verify the same variants without uploading APKs.

Concurrency is grouped by workflow and pull request number or ref. New runs
cancel superseded running pull request runs, but do not cancel running `main`
builds.

## Security, privacy, and contributions

Read [SECURITY.md](SECURITY.md) before reporting a vulnerability, [PRIVACY.md](PRIVACY.md) for
data-handling and local storage details, and [CONTRIBUTING.md](CONTRIBUTING.md) before
contributing. Never publish a real server address, account identifier, production log, or secret.

## License

JellyWrist is released under the [MIT License](LICENSE). Third-party open-source attributions
and full license texts (including GNU LGPL-3.0 + GPL-3.0 for the Jellyfin Kotlin SDK) are
provided in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) and in the in-app
**Settings → Open-source licenses** screen.
