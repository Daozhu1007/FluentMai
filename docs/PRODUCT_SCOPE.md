# Product Scope

FluentMai Android manages separate local profiles for mainland China, International and Japan. Players can browse the offline catalog, compare charts, set session goals and review their best scores. See the [regional guide](ANDROID_040.md) for browser file import, coverage limits and privacy.

The mainland China workflow also supports Wahlap authorization, optional community uploads and fitted recommendations.

## In Scope

- Local Room database ownership.
- Real Wahlap auth URL import.
- Fixture-based import tests.
- Score browsing.
- Quarantine for abnormal records.
- Per-profile score identity, regional B50 and optional manual review of ambiguous legacy scores.
- Song type and song ID handling for upload compatibility.
- Diving Fish and LXNS upload clients.
- Android Keystore-backed encrypted storage for Diving Fish and LXNS upload tokens.
- Privacy-safe logs and UI messages.

## Deferred

- Persistent account login.
- Cloud sync.
- AI recommendations.
- Community features.
- Multi-game support.
- Overseas plate tracking and fitted recommendations.

## Reference

MaiproberPlus validated the local Wahlap import direction and remains a read-only reference. FluentMai Android should keep its own module boundaries, tests, and data model.
