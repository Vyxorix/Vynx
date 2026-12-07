# VYNX

**VYNX** (`com.vyxorix.vynx`) is a free, open-source, offline-first, privacy-first personal productivity workspace and encrypted Private Vault for Android, built with Kotlin, Jetpack Compose, and Material 3 under **GNU GPL-3.0**.

## Core Principles
- **Offline-first & zero network:** No `INTERNET` permission, no accounts, no cloud dependencies, no analytics, no telemetry, and no advertising SDKs.
- **Explicit clipboard policy:** Clipboard capture operates 100% manually in the foreground (Paste/Capture actions, manual entry, or Android Share Sheet) — zero hidden background clipboard listeners.
- **Real cryptographic isolation:** Private Vault notes, snippets, and attachments are encrypted with `AES/GCM/NoPadding` (256-bit keys) in dedicated storage isolated from standard search, recents, and home widgets.

## Features (v0.1.0)
- **Home Dashboard & Organization:** Overview metrics, customizable pinned/recent/favorite sections, nested collections with colors & icons, non-destructive collection deletion, tag management, and bulk actions.
- **Clipboard Engine:** Manual & foreground clipboard capture, Share Sheet intake (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` for text, URLs, and non-video files), duplicate detection, configurable retention, and Trash recovery.
- **Notes, Markdown & Code Snippets:** Plain text, Markdown live preview, code snippets with language labels, crash-safe debounced + lifecycle autosave, and local document/image attachments (`FileProvider`).
- **Universal Search:** Room FTS4 (`unicode61`) + metadata search across ordinary workspace items, collections, tags, and templates, with history and combined filters. Vault items are strictly excluded.
- **Offline Text Toolkit, Templates & Workflows:** JSON format/validate/minify, Case Converter, Whitespace Cleanup, Word/Char Counter, URL/Base64/SHA-256, Regex Tester, Markdown preview, `{{variable}}` templates, and multi-step local workflows.
- **App Lock & Private Vault:** Password/PIN + optional `AndroidKeyStore` biometric key wrapping, progressive cooldown, inactivity & background auto-lock, `FLAG_SECURE`, and isolated `vault_items` / `vault_blobs`.
- **Backup, Restore & Android Integration:** Authenticated `.vynxbak` & portable `.zip` exports with SHA-256 verification, non-mutating restore preview + conflict strategies (`Skip`, `Replace`, `Keep both`), WorkManager scheduled folder backups, Home Screen Widget, and App Shortcuts.

## Building & CI Verification
VYNX targets Android API **26–37** (`compileSdk = 37`, `targetSdk = 37`, JDK 17, Gradle 9.6.0). All builds, lint, unit/Robolectric tests, and release/debug APKs are validated via `.github/workflows/android-ci.yml`:
```bash
gradle testDebugUnitTest --stacktrace
gradle lintDebug --stacktrace
gradle compileDebugAndroidTestKotlin --stacktrace
gradle assembleDebug --stacktrace
gradle assembleRelease --stacktrace
```

## Documentation
- [User Guide](docs/USER-GUIDE.md)
- [Vault Security Architecture & Review](docs/VAULT-SECURITY-REVIEW.md)
- [Release Notes (v0.1.0)](docs/RELEASE-NOTES-v0.1.0.md)

## License
Licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE).
