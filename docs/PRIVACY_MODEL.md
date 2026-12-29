# Privacy Model

The local Room database is the app's source of truth for imported score data.

The app must not persist or log:

- Cookie values
- Raw HTML
- Full authentication URLs
- Wahlap login and Cookie-import input values

Wahlap auth URLs and Cookie import values remain only in current UI/app state. Diving Fish and LXNS upload tokens are persisted only after the user enters them: their values are encrypted with AES-GCM using a non-exportable key held by Android Keystore, and only ciphertext is stored in app-private preferences. They are never written to Room, included in Android backup (`allowBackup=false`), or logged. Clearing a token field removes its stored value; clearing app data or uninstalling removes the stored tokens.

Logs and user-visible diagnostic text must be redacted before display or printing. Redaction covers credential fields, authentication URLs, HTML blocks/tags, input values, and token-like API response text.

Upload responses from Diving Fish and LXNS are treated as untrusted diagnostic text and are sanitized before being shown in the app.

Import diagnostic JSON is an explicitly user-initiated, local document export.
Its allowlist contains fixed stage/category/failure identifiers, app/schema
version, report timestamp, bounded timings, HTTP status/count aggregates, and
parser/persistence counts. It never exports URLs, credentials, headers, bodies,
HTML, raw logs, exception messages, personal score records, account/device
identifiers, or private paths. The latest typed report and minimal interruption
marker are stored as bounded atomic snapshots in app-private no-backup storage;
an export snapshot is pinned only for the system document-save flow. There is no
telemetry or automatic upload. See [IMPORT-OBS-1](research/auth-net/device-history/IMPORT-OBS-1.md).

## Android regional profiles

Each profile uses its own Room file, favorite list, visit baseline, display profile and optional upload tokens. The legacy mainland China profile keeps its existing file and preference names. Theme and app behavior settings are shared. A chart comparison reads matching scores across local profiles on this device. Anyone who can open FluentMai can switch profiles. Deleting an inactive profile removes its local records and profile preferences after confirmation.

For International and Japan, the system browser owns login and card selection. FluentMai reads only the files that the player shares or selects. It parses HTML, MHTML or JSON locally without executing scripts or loading embedded resources. It stores normalized score fields, import counts and the player display name when available. The app database excludes original pages, SEGA credentials and authentication sessions. Files may remain in Downloads or the sharing provider. They can contain personal information and should be protected or deleted after import.

Regional catalog checks request public DXRating data. Covers load from the regional image service or LXNS when a chart is shown. These requests expose ordinary network metadata and may identify which cover was requested. Score uploads to community services are limited to the mainland China workflow.
