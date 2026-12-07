# CLYRO Vault Security & Boundary Review

## 1. Threat Model & Goals
CLYRO’s Private Vault protects user-designated sensitive text, notes, snippets, URLs, and file attachments on Android against:
- Accidental leakage through normal UI surfaces (Home Dashboard, Universal Search, FTS index, Clipboard history, Home Screen Widgets, Android Recents screenshots).
- Casual inspection of SQLite tables or internal files without user authentication.
- Tampering with encrypted Vault items or exported backups.

CLYRO operates offline-only (`no INTERNET permission`) with no user accounts or cloud sync. While the device is unlocked and the Vault session is actively unlocked by the user, the 256-bit Data Encryption Key (`DEK`) is held in process memory until locked, backgrounded, or timed out.

## 2. Cryptographic Design (`VaultCryptoEngine` & `VaultSessionManager`)
- **Cipher:** `AES/GCM/NoPadding` with 256-bit keys, fresh 96-bit `SecureRandom` IV per encryption, 128-bit authentication tag, and Additional Authenticated Data (`AAD`) binding (`item.id` for DB records, `blobId` for encrypted files, explicit format AAD tags for `.clyrovault` / `.clyrobak`).
- **Key Derivation & Separation:**
  - Authentication verifier hash: `PBKDF2WithHmacSHA256` (`120,000` iterations, random 16-byte `authSalt`), verified in constant time via `MessageDigest.isEqual`.
  - Key Encryption Key (`PasswordKEK`): separate 16-byte `kekSalt`, `PBKDF2WithHmacSHA256` (`120,000` iterations) wrapping the random 256-bit `DEK`.
- **Biometric Key Wrapping:** When enabled by an unlocked user, `AndroidKeyStore` generates a non-exportable AES-256-GCM key requiring strong user authentication (`setUserAuthenticationRequired(true)`, `setInvalidatedByBiometricEnrollment(true)`). `BiometricPrompt.CryptoObject` unwraps a biometric copy of `DEK`. Biometric prompt checks alone are never treated as encryption.
- **Brute-force Protection:** Five consecutive failed password/PIN attempts trigger persistent progressive cooldown lockouts (`30s`, `60s`, `120s`, `300s`).
- **Memory & Metadata Storage:** Plaintext passwords/PINs and unwrapped `DEK`s are never saved to preferences or Room. `vault_metadata.json` stores only salts, verifier hashes, wrapped `DEK`s, and lockout timestamps; active in-RAM `DEK` bytes are zero-filled (`fill(0)`) on lock, backgrounding (`ON_STOP` excluding configuration changes), and inactivity timeout.

## 3. Storage & Surface Isolation
- **Database Isolation:** Sensitive records live strictly in `vault_items` (`encrypted_payload: BLOB`) with no foreign keys or triggers feeding `content_items` or `content_items_fts`. Encrypted files are written as AES-GCM ciphertext blobs under `filesDir/vault_blobs/<blobId>.enc`.
- **Access Boundary:** `VaultRepository` validates `sessionManager.requireUnlockedDek()` on every read, write, move, decrypt, export, and import call, throwing `VaultLockedException` when locked.
- **Surface Protection:** `MainActivity` toggles `WindowManager.LayoutParams.FLAG_SECURE` when the App Lock gate is visible or inside `VaultScreen` (configurable). `ClyroWidgetSnapshotBuilder` queries only `protection_scope = 'STANDARD'` rows and hides item titles if App Lock is active. Android system auto-backup (`android:allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`) excludes all internal app files and databases.

## 4. Backup Security & Recovery Limitations
- **Encrypted Backups (`.clyrovault` / `.clyrobak`):** Protected with passphrase-derived `PBKDF2WithHmacSHA256` (`120,000` iterations) + `AES/GCM/NoPadding` + SHA-256 manifest and attachment checksum validation prior to DB/file mutation.
- **Unattended & Unencrypted Backups:** Both `.zip` workspace exports and WorkManager scheduled backups strictly exclude Private Vault data (`includesVault = false`) so no plaintext secrets or passphrases ever reside in DataStore or unencrypted archives.
- **Recovery Limitation:** Loss of password/PIN without an exported encrypted backup + passphrase results in permanent cryptographic unrecoverability of Private Vault data. This limitation is surfaced directly in the Vault onboarding gate and Settings.
