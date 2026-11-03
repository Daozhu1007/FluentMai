# Android platform

## Status

Android is FluentMai's primary maintained platform and is published as Beta. The current release is `v0.3.1-beta`.

- Minimum Android version: Android 8.0 (`minSdk 26`)
- Target SDK: 34
- Current application version: `0.3.1-beta` (`versionCode 15`)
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

The current Beta APK is debug-signed because trusted release signing material is intentionally absent from the repository. Keep an external backup before upgrading and do not uninstall the previous compatible debug-signed build if local data must be retained.
