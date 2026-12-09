# CYON for Android

Android version of the CYON ("Choose Your Own Narrative") podcast app. It is a
port of the iOS app ([jaap-dekkinga/CYON](https://github.com/jaap-dekkinga/CYON))
and uses the same TuneURL SDK as the TuneURL Radio Android app.

- Search Apple's podcast directory, browse episodes, mark favorites
- Plays episodes from a local cache (S3 mirror first, as on iOS), with
  background playback, notification and Bluetooth controls
- Finds **TuneURL moments** in each episode and shows their call to action
  (coupon, poll, web page, call, SMS, bookmark this moment)
- **CYOA stories**: at a choice moment the listener picks the next branch, or the
  default plays after 20 seconds
- Like / dislike / love reactions and bookmarks, reported as on iOS
- Downloads for offline listening, bookmarks list

## Tech stack

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer + MediaSession ·
OkHttp · Gson · Coil · Coroutines/Flow · Navigation Compose. Ports-and-adapters
architecture with a manual composition root.
minSdk 26, targetSdk/compileSdk 37. AGP 9.5, Gradle 9.6, JDK 17+.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) (C4 diagrams, contracts, risks)
and [docs/adr/](docs/adr/) for the decisions.

## Build

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Release builds are signed with the key from `local.properties`
(`release.storeFile`, `release.storePassword`, `release.keyAlias`,
`release.keyPassword`) or the `KEYSTORE_*` CI secrets; otherwise unsigned.

## Testing TuneURL moments

Debug builds show a scan status line on the player artwork and log with the tags
`CYON-TURL` and `CYON-CYOA` (`adb logcat -s CYON-TURL CYON-CYOA`).

- Search **ashford** (debug builds): starts the Ashford House Affair CYOA test
  story from its first episode.
- Search **cyon**: lists the CYON_Example show at the top.

The moment scanner is new on Android and needs on-device validation; see
[ADR 0003](docs/adr/0003-file-scan-on-android.md).

## Licence

The TuneURL SDK binary in `app/libs/` is proprietary
(`app/libs/LICENSE-TuneURL-SDK.txt`).
