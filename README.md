# FluentMai

[English](README.md) | [简体中文](README.zh-CN.md)

| Platform | Status | Download | Notes |
| --- | --- | --- | --- |
| Android | Beta | [Android APK](https://github.com/Daozhu1007/FluentMai/releases/tag/v0.4.0-beta) | Primary maintained platform; optimized signed Beta |
| iOS | Experimental Beta | [unsigned IPA](https://github.com/Daozhu1007/FluentMai/releases/tag/v0.2.4-beta) | User self-signing required; iOS 17+ |
| Windows | Alpha / Development | Source only | Independent desktop implementation under `windows/` |

FluentMai is an unofficial maimai DX companion. The Android app keeps separate cards for mainland China, International and Japan. Look up charts offline, set goals for an arcade session and review improvements after your next import.

The platforms do not promise identical features, storage formats, or release dates. Android and iOS share selected Kotlin Multiplatform domain code in `core/model`; Windows remains a separate Python/PyQt6 application. Android data migration and Room schema guarantees do not apply to iOS or Windows.

## Platform guides

- [Android](docs/platforms/android.md) — Kotlin, Jetpack Compose, Room, and the current public Beta.
- [iOS](docs/platforms/ios.md) — SwiftUI with the KMP domain layer and a real unsigned `iphoneos arm64` IPA for self-signing.
- [Windows](docs/platforms/windows.md) — the independent PyQt6 desktop codebase, currently source-only.

## Product scope

Across the product, FluentMai focuses on importing, validating, browsing, and analyzing score data locally. Platform capabilities currently differ:

- Android supports Wahlap authorization or manual import for mainland China and saved web pages or DXRating JSON for International and Japan. Each profile has separate B35, B15 and Rating calculations. Compare regions in chart details. Plate progress, fitted recommendations and community uploads are available on mainland China profiles.
- iOS is an experimental SwiftUI client backed by the shared KMP score/Rating domain layer. Its unsigned IPA is a real device build, but it must be signed by the user before installation.
- Windows provides an independent local SQLite database, manual import flows, score and chart browsing, catalog caches, and a PyQt6 desktop UI. It does not share Android's database or migration path.

See [Product Scope](docs/PRODUCT_SCOPE.md), [Privacy Model](docs/PRIVACY_MODEL.md), and [Third-Party Notices](THIRD_PARTY_NOTICES.md) for the detailed boundaries.

## Releases

Current mobile releases:

- `v0.4.0-beta` — Android optimized signed Beta APK (versionCode 19).
- `v0.2.4-beta` — iOS unsigned `iphoneos arm64` IPA (unchanged).
- Windows does not yet have a public release. CI artifacts are development evidence, not a Windows release.

Future platform-specific tags use these forms:

- `vX.Y.Z-android-beta.N`
- `vX.Y.Z-ios-alpha.N`
- `vX.Y.Z-windows-alpha.N`

Platforms follow independent release cycles; the earlier `v0.2.4-beta` synchronized Android and iOS test artifacts under one tag.

### Android quick start

1. Tap the profile name to create a card in the desired region. On upgrade, the original database belongs to the default mainland China card.
2. Open **导入**. For International or Japan, sign in and select a card in your system browser. Save the profile and difficulty pages, then share the files with FluentMai or open them from the app. Review the player, region and coverage before confirming.
3. Use the add button on a chart to set a target in **出勤**. Start a session before playing. Import again before ending it to review your progress.

See the [regional import and session guide](docs/ANDROID_040.md). The overseas HTML parser has been tested with synthetic samples. Real player exports are still needed to verify compatibility.

## Repository layout

- `app/`, `feature/`, and most `core/` modules — Android application and its Kotlin domain/data layers.
- `core/model/` — Kotlin Multiplatform domain code shared by Android and iOS.
- `iosApp/` — experimental SwiftUI application.
- `windows/` — independent Python/PyQt6 Windows application.
- `scripts/ios/` and `scripts/windows/` — platform build and validation helpers.
- `docs/platforms/` — per-platform status, setup, build, and limitation notes.
- `.github/workflows/` — path-isolated Android, iOS, and Windows validation.

## Build and test

Android on Windows:

```powershell
.\gradlew.bat test
.\gradlew.bat :app:assembleDebug
```

iOS requires macOS, Xcode, JDK 17, and XcodeGen. See [the iOS platform guide](docs/platforms/ios.md).

Windows:

```powershell
python -m pip install -r windows/requirements.txt
python -m pytest -q windows/tests
.\scripts\windows\smoke_test.ps1 -Mode source
.\scripts\windows\build_portable.ps1
```

Detailed Windows commands and known limitations are in [windows/README.md](windows/README.md).

## Screenshots

Captured on an Android 14 emulator using synthetic player names and scores.

| Scores | Library | Session review |
| --- | --- | --- |
| <img src="docs/screenshots/v040/scores.png" width="250" alt="Scores"> | <img src="docs/screenshots/v040/catalog.png" width="250" alt="Library"> | <img src="docs/screenshots/v040/visit.png" width="250" alt="Session review"> |

| Chart details | Regions | Tablet |
| --- | --- | --- |
| <img src="docs/screenshots/v040/chart.png" width="250" alt="Chart details"> | <img src="docs/screenshots/v040/regions.png" width="250" alt="Regions"> | <img src="docs/screenshots/v040/tablet.png" width="250" alt="Tablet"> |

## Privacy and security

- Never commit real Cookies, Authorization headers, Import Tokens, LXNS tokens, full authentication URLs, raw Wahlap HTML, user databases, or diagnostic dumps.
- Android and Windows use separate local databases; no cross-platform migration guarantee currently exists.
- Uploads to supported community services are optional and user-triggered.
- Release signing credentials, certificates, and passwords are not stored in this repository.
- Unlicensed game artwork is not bundled with the Windows source or CI artifact; covers are resolved from user cache or runtime providers.

## Disclaimer

FluentMai is an independent, unofficial fan-made tool. It is not affiliated with, authorized by, or endorsed by SEGA, Wahlap, Diving Fish, LXNS, or their operators. Game names, artwork, music metadata, and trademarks belong to their respective owners. Upstream services can change without notice; keep independent backups of important data.
