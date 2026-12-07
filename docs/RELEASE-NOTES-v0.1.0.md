# CLYRO v0.1.0 Release Notes

## Overview
Initial v0.1.0 release of **CLYRO**, an offline-first, privacy-first personal productivity workspace and encrypted Private Vault for Android (`com.vyxorix.clyro`, GNU GPL-3.0).

## Highlights
- **Core Workspace & Organization:** Home overview dashboard, nested collections with custom accent colors and icons, tags, bulk actions, archive, and recoverable Trash.
- **Explicit Clipboard & Share Sheet Intake:** Manual and foreground clipboard capture plus Android `ACTION_SEND` / `ACTION_SEND_MULTIPLE` handling for text, URLs, and supported non-video files.
- **Notes, Code Snippets & Attachments:** Plain text, Markdown live preview, code snippets with language labels, debounced + lifecycle autosave, and local file attachments opened via `FileProvider`.
- **Universal Search:** Fast local FTS4 + metadata filtering across standard workspace items, collections, tags, and templates, strictly excluding Vault items.
- **Offline Text Toolkit, Templates & Workflows:** 8 offline text/encoding/crypto/regex tools, `{{variable}}` templates, and multi-step sequential workflows.
- **App Lock & Private Vault:** AES-256-GCM encrypted `vault_items` + `vault_blobs/`, `PBKDF2WithHmacSHA256` key derivation, optional `AndroidKeyStore` biometric key wrapping, auto-lock, `FLAG_SECURE`, and discreet configurable entry points.
- **Backup, Restore & Android Integration:** Versioned `.clyrobak` (authenticated AES-256-GCM) and `.zip` backups with SHA-256 manifest verification, restore conflict preview (`Skip`, `Replace`, `Keep both`), staged atomic restores, WorkManager scheduled folder backups, Home Screen Widget, and App Shortcuts.

## Explicitly Excluded / Deferred in v1
- **Background clipboard polling:** Intentionally skipped to respect Android restrictions and privacy expectations; clipboard capture is strictly explicit in-foreground or via Share Sheet.
- **Video attachments:** Explicitly out of scope for v1 (`video/*` MIME types are rejected cleanly).
- **Cloud sync / telemetry / analytics / user-defined database schemas:** Excluded by design; CLYRO declares zero `INTERNET` permission.

## Build Artifacts & Verification
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (CI artifact: `clyro-debug-apk`)
- Release APK (unsigned): `app/build/outputs/apk/release/app-release-unsigned.apk` (CI artifact: `clyro-release-apk`)
- Sign `app-release-unsigned.apk` with your release keystore (`apksigner` / Android Studio) prior to distribution outside testing.

## Third-Party Open-Source Licenses
All runtime libraries bundled in CLYRO are Apache-2.0 licensed and compatible with GNU GPL-3.0:
- Kotlin Standard Library, Coroutines, Serialization (JetBrains — Apache-2.0)
- Jetpack Compose & Material 3, AndroidX Core/Activity/Lifecycle/Navigation/Room/DataStore/Biometric/WorkManager (Google AOSP — Apache-2.0)
- Test-only dependencies: JUnit4 (EPL-1.0), Robolectric (MIT), AndroidX Test / Espresso (Apache-2.0)
