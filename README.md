<div align="center">

# Vynx

**Private. Offline. Yours.**

A free, open-source personal productivity workspace for Android.
Clipboard manager · Notes · Collections · Text tools · Encrypted vault

[![Release](https://img.shields.io/github/v/release/Vyxorix/Vynx?color=FFB020&style=flat-square)](https://github.com/Vyxorix/Vynx/releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-FFB020?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-FFB020?style=flat-square)](https://github.com/Vyxorix/Vynx)

[Download APK](https://github.com/Vyxorix/Vynx/releases/latest) · [Privacy Policy](https://vyxorix.github.io/Vynx/privacy-policy) · [Report a bug](https://github.com/Vyxorix/Vynx/issues)

</div>

## What is Vynx

Vynx is a free, open-source Android productivity workspace designed for people who want their notes, clipboard history, reusable text workflows, and sensitive secrets stored strictly on their own device. There are no accounts, no cloud syncing, no telemetry, and zero internet permissions in the application manifest.

Every ordinary workspace item — notes, Markdown documents, code snippets, clipboard captures, collections, tags, templates, and workflows — is stored locally in an indexed Room database with full-text search. Sensitive records and imported files inside the Private Vault are encrypted with Android Keystore-backed AES-GCM and remain isolated from standard workspace search, home widgets, and screenshots.

## Features

| Feature | Description |
|---|---|
| Clipboard manager | Save, search, pin, tag and protect clipboard history |
| Notes & snippets | Plain text, Markdown, rich text, code — with Zen mode |
| Collections & tags | Organize with nested collections and multiple tags |
| Universal search | Full-text search across all content types using FTS4 |
| Text toolkit | 11 offline tools — JSON, Base64, regex, SHA-256 and more |
| Templates | Reusable text templates with variable substitution |
| Workflows | Configurable text transformation pipelines |
| Private vault | AES-GCM encrypted local storage with biometric lock |
| Backup & restore | Encrypted export and import with integrity verification |
| App lock | Biometric or PIN lock for the entire app |
| Widgets & shortcuts | Home screen widgets and app shortcuts |

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="190" alt="Home workspace" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="190" alt="Note editor" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="190" alt="Clipboard manager" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="190" alt="Offline text toolkit" />
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="190" alt="Collections and tags" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="190" alt="Universal search" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" width="190" alt="Private Vault lock screen" />
</p>

## Installation

### Direct download (recommended)

1. Go to [Releases](https://github.com/Vyxorix/Vynx/releases/latest)
2. Download `Vynx.apk`
3. Enable "Install from unknown sources" in Android Settings if prompted
4. Open the downloaded APK and install

### F-Droid

> F-Droid submission in progress. Coming soon.

### Build from source

```bash
git clone https://github.com/Vyxorix/Vynx.git
cd Vynx
gradle assembleRelease
```

Requirements: JDK 17, Gradle 9.6.0, Android SDK (API 37)

## Architecture

Vynx uses a clean single-module layered architecture separating Presentation (Jetpack Compose screens, ViewModels, and Material 3 design system), Domain (models, repository contracts, offline tools, template/workflow engines), Data (Room database, DataStore preferences, repository implementations, FTS4 search), and Platform integrations (Keystore biometric helper, SAF backup worker, Share Sheet, and home widget provider).

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Database | Room + FTS4 |
| Preferences | DataStore |
| Async | Coroutines + StateFlow |
| Navigation | Navigation Compose |
| Security | Android Keystore + AES-GCM |
| Background | WorkManager |
| Build | Gradle with version catalogs |
| CI | GitHub Actions |

```text
com.vyxorix.vynx
├── core/        # Common utils, Room DB, DataStore, design system, navigation, Keystore crypto, UI
├── data/        # Local storage, FTS4 search helpers, repository implementations
├── domain/      # Domain models, repository interfaces, text toolkit, template & workflow engines
├── feature/     # Backup, Clipboard, Collections, Home, Notes, Search, Settings, Tools, Vault
└── platform/    # BiometricPrompt, Android clipboard/share, SAF reader, WorkManager, Widget
```

## Privacy

Vynx requests **no internet permission**. All data stays exclusively on your device, with zero analytics, zero ads, and zero cloud servers.

Read the full policy at [https://vyxorix.github.io/Vynx/privacy-policy](https://vyxorix.github.io/Vynx/privacy-policy).

## Contributing

Bug reports and feature requests are welcome via [GitHub Issues](https://github.com/Vyxorix/Vynx/issues).

If you'd like to contribute code, open an issue first to discuss what you'd like to change.

## License

Vynx is licensed under the [GNU General Public License v3.0](LICENSE).

You are free to use, modify and distribute this software under the terms of the GPL-3.0.

---

<div align="center">
Built by <a href="https://github.com/Vyxorix">Vyxorix</a>
</div>
