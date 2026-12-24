# Google Play listing and release

Everything the Play Console asks for JellyWrist (`com.leophir.jellywrist`), ready to copy.

| Item | Source |
| --- | --- |
| Name, short and full description | [`listing/en-US`](listing/en-US), [`listing/fr-FR`](listing/fr-FR) (30, 80 and 4,000 characters at most) |
| Icon, 512 × 512 | [`jellywrist-icon-512.png`](../brand/jellywrist-icon-512.png) |
| Feature graphic, 1024 × 500 | [`graphics`](graphics), one per language, drawn from `feature-graphic.html` |
| Wear OS screenshots | [`graphics/screenshots`](graphics/screenshots), six taken on a watch in English on 2026-12-24, with a made-up music library. When retaking one: square, at least 384 × 384, PNG without transparency (a watch capture has an alpha channel, remove it), app interface only, no frame, mask or added text. Show only covers we have the right to publish, which excludes the demo server's. |
| Category, price | Music & Audio, free. A free app can never become paid. |
| Privacy policy | https://leophir.com/jellywrist/privacy, kept in step with [`PRIVACY.md`](../../PRIVACY.md) |

Keep the listing true to the released version: Google rejects a Wear OS app whose description or
screenshots do not match it. The listing must mention Wear OS and the tile.

## App content answers

| Form | Answer |
| --- | --- |
| Ads | No |
| Advertising ID | Not used |
| Target audience | 18 and over. This does not stop younger people from installing the app, and it keeps the app out of the Families policy. |
| Content rating | No violence, sex, drugs, gambling, purchases, location sharing or contact between users. If asked about content that is not part of the download: the app plays music from the user's own server. |
| News, health, finance, government | None of them |
| App access | Restricted, see "Reviewer access" |
| Data safety | No data collected, no data shared, see below |

### Data safety

Answer: **No** to "Does your app collect or share any of the required user data types?" (owner's choice,
2026-12-24).

- The developer receives nothing: no analytics, crash reports, ads or developer-run server.
- The watch talks only to the Jellyfin server its user enters. The Jellyfin SDK sends that server the
  session token, the watch's name and its `ANDROID_ID`.
- **This is a judgement call.** Google counts data as collected once it leaves the device, even when an
  SDK sends it to someone else's server. It exempts uploads to the user's own cloud storage, which is the
  closest case to a personal server. Jellyfin's own Android app and Finamp both declare no data
  collected and none shared (checked 2026-12-24).
- If Google objects, give the stricter answer: declare **User IDs** and **Device or other
  IDs**, required, for app functionality only, not shared. Answer **No** to encryption in transit,
  because HTTP servers are supported.

### Foreground services

Each type needs a video link. Film the watch and upload the videos as unlisted.

| | `dataSync` | `mediaPlayback` |
| --- | --- | --- |
| Use case | Network transfer: upload or download | Media playback |
| What it does | Downloads the music the user chose with "Keep on watch" from their own Jellyfin server, so it can be played offline. A notification and a watch face icon show the progress. | Plays the downloaded music through Bluetooth headphones while the screen is off or another app is open. The system media controls are shown. |
| If it is deferred or interrupted | The music is missing when the user leaves home without their phone. An album takes several minutes, longer than the screen stays on. | The music stops during a run or a walk. |
| The video shows | Opening an album, tapping "Keep on watch", then the progress on the sync screen | Pressing play with headphones connected, then leaving the app while the music continues |

## Reviewer access

These steps were followed on a watch on 2026-12-24: sign-in with a Quick Connect code, then an album
downloaded and played. The server holds five songs and is reset every day, and it is not ours: check that it
answers before each review.

Paste this under App access, with user name `demo` and no password:

```text
JellyWrist is a client for Jellyfin, a self-hosted media server. It needs a server to sign in. Please use the public Jellyfin demo server.

1. On the watch, open JellyWrist and enter this server address: https://demo.jellyfin.org/stable
   Then tap the arrow on the watch keyboard to submit it.
2. The watch shows a 6-digit Quick Connect code.
3. On a computer or phone, open https://demo.jellyfin.org/stable/web/ in a browser and sign in as "demo" with an empty password.
4. In the same browser tab, open https://demo.jellyfin.org/stable/web/#/quickconnect, enter the code and confirm. The watch signs in by itself.
5. On the watch, open the library, choose an album and tap "Keep on watch". Wait for the download to finish.
6. Connect Bluetooth headphones to the watch, then press play.

Without Bluetooth audio, pressing play opens the system output picker instead of starting the music. This is intended: JellyWrist does not play through the watch speaker.

The demo server is reset every day at 06:00 US Eastern Time. If the watch says that the session has expired, sign out in Settings and start again from step 1.

No purchase or paid feature exists in the app.
```

## Release steps

The upload key and its passwords stay on the maintainer's machine, never in the repository or in CI.

1. Create the upload key once, outside the repository, and keep a backup of the file and its passwords:

   ```bash
   keytool -genkeypair -keystore ../jellywrist-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Create the gitignored `keystore.properties` at the repository root with `storeFile`, `storePassword`,
   `keyAlias` and `keyPassword`.
3. Raise `versionCode` in `app/build.gradle.kts` for every upload after the first, and move the changelog's
   `[Unreleased]` entries under the version.
4. Build and check the bundle:

   ```bash
   ./gradlew clean bundleRelease
   ./scripts/check-release-bundle.sh
   jarsigner -verify app/build/outputs/bundle/release/app-release.aab
   ```

5. In the Play Console, create the app, then use Test and release → Advanced settings → Form factors to add
   Wear OS. Fill in the listing and the App content answers above.
6. Upload the bundle to a closed test and accept Play App Signing. The package name is final from this upload.
7. Read the pre-launch report, then opt in to Wear OS review and start the rollout.

Google's rules:
[Wear OS app quality](https://developer.android.com/docs/quality-guidelines/wear-app-quality),
[publishing a Wear OS app](https://developer.android.com/training/wearables/packaging),
[foreground services](https://support.google.com/googleplay/android-developer/answer/13392821),
[data safety](https://support.google.com/googleplay/android-developer/answer/10787469).
