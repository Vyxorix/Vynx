# CLYRO v0.1.0 User Guide

## Navigation
CLYRO uses five top-level tabs:
- **Home:** Workspace summary, Quick Capture, New Note, pinned items, recently accessed items, and favorite collections.
- **Clipboard:** Foreground capture from the system clipboard (`Paste clipboard`), manual entry, and filters (`History`, `Pinned`, `Favorites`, `Archive`, `Trash`).
- **Collections:** Nested folders/collections, tags manager, multi-select bulk move/tag/archive/trash, and Note/Snippet creation.
- **Tools:** Offline Text Toolkit, reusable `{{variable}}` Templates, and multi-step text Workflows.
- **Search:** Instant FTS4 local search across ordinary notes, snippets, clipboard entries, collections, tags, and templates.

Settings is accessible from the gear icon in the top bar.

## Capturing & Sharing Content
- **Clipboard:** CLYRO never silently polls your clipboard in the background. Tap **Capture** / **Paste clipboard** when in the app, or share text/links/files into CLYRO from any Android app via the **Share Sheet**.
- **Share Sheet Intake:** Sharing text, URLs, or supported non-video files lets you preview, customize the title/collection, and save into **Clipboard**, **Note / Workspace**, or **Private Vault**. Video files are not supported in v1.
- **Attachments:** Inside Note Editor, tap **Attach file** to store supported images, PDFs, documents, or files in private app storage (16 MB max per file).

## Security & Private Vault
- Open Private Vault via **Settings → Open Private Vault**, the discreet lock icon (configurable), or the title gesture shortcut (`Double-tap CLYRO` / `Long-press CLYRO`).
- Set a password/PIN (at least 4 characters). Optionally enable **App Lock** and **Biometric unlock** in Settings.
- > **Important Recovery Warning:** CLYRO has zero internet permissions or cloud servers. If you forget your password/PIN and do not have an encrypted backup + backup passphrase, Vault data is permanently unrecoverable.

## Backup & Restore
- **Encrypted Backup (`.clyrobak`):** Exports collections, tags, workspace items, attachments, templates, workflows, non-secret preferences, and (when Vault is unlocked and opted in) encrypted Vault records, authenticated with AES-256-GCM and SHA-256 checksums.
- **Workspace ZIP (`.zip`):** Exports ordinary workspace data and attachments only. Private Vault data is strictly excluded.
- **Restore Preview:** Before modifying any local data, CLYRO verifies every SHA-256 checksum, shows item and conflict counts, and lets you choose **Skip existing**, **Replace matching**, or **Keep both**. Failed or tampered backups leave existing local data untouched.
- **Scheduled Local Backups:** Pick a local folder via the Android document picker, choose Daily or Weekly frequency, and optionally require battery-not-low. Scheduled backups export ordinary `.zip` snapshots (Vault excluded) and keep the latest 3 verified auto-backups.

## Home Screen Widget & App Shortcuts
- Long-press the CLYRO launcher icon for **Capture**, **New Note**, **Search**, and **Toolkit** shortcuts.
- Add the **CLYRO** Home Widget for quick actions and up to 3 recent active workspace items. Private Vault items never appear on widgets, and enabling **App Lock** hides item titles on the widget.
