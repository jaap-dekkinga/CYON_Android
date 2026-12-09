# app/libs

`tuneurl-sdk.aar` is the TuneURL SDK for Android, the same binary the
TuneURL Radio app ships (`jaap-dekkinga/android_radio_app_tuneurl_sdk`,
`app/libs/`). It provides the native fingerprinting library and the TuneURL web
API client.

- **Version:** see `TUNEURL_SDK_VERSION`.
- **Licence:** proprietary (see `LICENSE-TuneURL-SDK.txt`); not covered by any
  open-source licence of this repository.
- The AAR does not bundle its dependencies. The app declares them in
  `app/build.gradle.kts`: OkHttp, Gson, kotlinx-coroutines-android, androidx.core.
- CYON uses the SDK's public native surface (`TuneURLNative`) and
  `TuneUrlApi.searchFingerprint`. See `docs/adr/0003-file-scan-on-android.md`
  for why, and for the SDK change that would replace the app-side scanner.
