# Android platform

## Status

Android is FluentMai's primary maintained platform and is published as Beta. The current release is [v0.3.4-beta](https://github.com/Daozhu1007/FluentMai/releases/tag/v0.3.4-beta).

- Minimum Android version: Android 8.0 (`minSdk 26`)
- Target SDK: 34
- Current application version: `0.3.4-beta` (`versionCode 18`)
- Technology: Kotlin, Jetpack Compose, Room, coroutines, Ktor, and modular Gradle

## Build and test

Requirements are JDK 17, an Android SDK capable of API 34 builds, and either `local.properties` with `sdk.dir` or a configured `ANDROID_HOME` / `ANDROID_SDK_ROOT`.

Windows:

```powershell
.\gradlew.bat test
.\gradlew.bat :app:assembleDebug
```

Unix/macOS:

```sh
./gradlew test
./gradlew :app:assembleDebug
```

The debug APK is generated under `app/build/outputs/apk/debug/`.

For performance testing and Android publication, build `:app:assembleRelease`. The optimized APK is
generated under `app/build/outputs/apk/release/`; it disables debugging and enables R8 code and
resource shrinking. This build currently retains the existing Beta signing identity for compatible
updates. Preserve its `app/build/outputs/mapping/release/mapping.txt` for error-stack retracing.
Debug builds are for development, not performance comparisons. See [performance notes](../android-performance.md).

## Data and privacy

Android stores validated score data in its local Room database. Import validation, deduplication, and quarantine are Android product features. Diving Fish and LXNS upload tokens are encrypted with Android Keystore-backed AES-GCM before being saved in app-private preferences, while raw import pages, Wahlap authorization URLs, and Cookie import values are not persisted.

Android Room migrations apply only to Android. They do not migrate data to iOS or Windows.

## Release notes

The current Beta APK is built as an optimized, non-debuggable release and signed with the original Beta certificate. Signing material remains outside the repository and its fingerprint is verified during the build. Keep an external backup before upgrading and do not uninstall the previous compatible debug-signed build if local data must be retained.

Download [FluentMai-v0.3.4-beta.apk](https://github.com/Daozhu1007/FluentMai/releases/download/v0.3.4-beta/FluentMai-v0.3.4-beta.apk) and open it with Android's package installer, or accept the in-app update prompt. The package remains `dev.fluentmai.android`, and an in-place upgrade preserves local Room data and preferences. The Release includes a SHA-256 checksum and the signing-certificate fingerprint.

WeChat authorization has no cumulative retry limit. After an authorization rejection, click **重新授权并打开微信** to create a new transaction and link. The app never retries authorization without a user click, allows only one active transaction, rejects old callbacks and cancellation commands, and cleans up capture resources on failure, cancellation or timeout. Idempotent score-page HTTP requests retain their existing bounded retry policy.

The optional background-permission introduction is shown once and can be skipped. Its selection persists; the background-access entry remains available in Settings. It does not open battery details on every authorization. VPN and notification permissions and the capture-ready handoff remain in place.

This release is verified with local fixture HTTP, Robolectric/Compose tests, persistence regressions, APK assembly and signature checks. Owner's phone was not modified or used for real WeChat authorization or an actual upgrade; device-specific installation, handoff latency and live OAuth behavior remain unverified for these exact release bytes.

Version 0.3.3 retains the existing interface, improves chart catalog queries and constant enrichment, and preserves upload compatibility handling. The About screen reads the version generated from the APK build configuration.

Version 0.3.4 rebuilds [Rating recommendations](../RATING_RECOMMENDATIONS.md) with Diving Fish fitted constants and three layers of filters.
