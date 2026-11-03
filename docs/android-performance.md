# Android performance changes — 2026-10-13

Primary scenario: scrolling, searching and filtering the chart catalog on less capable phones.

## Implementation

- Publish a non-debuggable, R8-optimized release build with resource shrinking, while retaining the existing Beta signature.
- Cache at most three chart sort orders as references to one immutable index. Filter, collect the first 500 visible results and count all matched completion statistics in one scan. The 500-result limit and all sorting/filter semantics are preserved.
- Compile level predicates once per request; pre-index chart identity keys, rank/FC/FS flags and comparison gaps. Cancel superseded scans cooperatively.
- Build color reference ranges and enrich catalog constants off the main thread. Refresh progress and check timestamps are separate from numeric chart data, so an unchanged revalidation does not re-index the whole catalog.
- Reuse in-memory constant caches; retain fitted-value map identity when values are unchanged. Live checks and source validation remain enabled.
- Index chart PC values once, remember formatted card fields, and allow cover decoding to follow actual layout constraints. Remove list cover crossfade work and reuse image request objects.
- Persist scroll position after scrolling settles, on leaving the page, and when the lifecycle stops, rather than writing saved state for every scroll frame.
- Convert repository snapshots off the UI thread and aggregate observed play counts in SQLite instead of loading every history row to count them. No schema migration or history deletion.
- Observe UI status only while the Activity is started. The foreground import service remains independent of the UI lifecycle.
- Bound simplified-query caching to 256 short queries and sort caching to three orders.

## Validation

The reproducible query fixture contains 10,000 charts and 5,000 scores. An initial local JVM run
measured p50/p95 query times of 2.791/10.212 ms before changes and 1.328/3.836 ms after changes.
These are query-kernel measurements on the development computer, not phone frame rates. JVM warmup,
host load and test order can change repeat measurements; no timing threshold gates correctness.

Tests cover the existing sort/filter rules, full statistics beyond the visible limit, cancellation,
numeric constant enrichment, unchanged-cache reuse, component previews and database persistence.
The full suite and optimized APK build passed. Device smoke checks use a dedicated Android 14
emulator restricted to two CPU cores and 2 GB RAM. Physical older phones still need comparison
testing; their CPU/GPU, storage and vendor firmware differ from this emulator.

The emulator loaded 5,502 charts, retained the list position across Home → Charts, successfully
searched `PANDORA` (nine matches), and switched Japanese-constant sorting from descending to
ascending without a crash. One matched scrolling sample (ten 200 ms swipes, software renderer)
reported p95 frame duration 28 ms / 3.03% missed frames for the old debug APK and 17 ms / 0.78%
for the optimized APK. Observed PSS was 205,932 KB vs 127,097 KB. These single emulator samples
are descriptive smoke evidence, not guaranteed hardware performance or a statistical benchmark.

The optimized test APK keeps the existing app version so it can replace the installed Beta with
the same signing identity. It is not automatically published to GitHub by this change.
