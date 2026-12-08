/*
 * Vynx — Private Workspace for Android
 * Copyright (C) 2026 Vyxorix (https://github.com/Vyxorix)
 *
 * This program is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software
 * Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://github.com/Vyxorix/Vynx
 */

package com.vyxorix.vynx.domain.model

/**
 * Authentication state of Vynx's encrypted Vault session.
 */
enum class VaultLockState {
    UNCONFIGURED,
    LOCKED,
    UNLOCKED
}

/**
 * Configurable discreet Vault entry button placement.
 */
enum class VaultEntryLocation(val label: String) {
    TOP_BAR_DISCREET("Subtle top bar icon"),
    SETTINGS_ONLY("Settings only")
}

/**
 * Optional convenience gesture shortcut routing to the Vault authentication gate.
 * Shortcut alone never bypasses authentication.
 */
enum class VaultGestureShortcut(val label: String) {
    NONE("Off"),
    DOUBLE_TAP_TITLE("Double-tap Vynx title"),
    LONG_PRESS_TITLE("Long-press Vynx title")
}

/**
 * Thrown whenever any repository path attempts to read, decrypt, write, export, or import
 * Vault content without an active unlocked session key.
 */
class VaultLockedException(
    message: String = "Vault authentication required before accessing protected content."
) : SecurityException(message)

/**
 * Metadata describing an encrypted Vault file/image/document attachment stored in private app files.
 */
data class VaultAttachmentMetadata(
    val blobId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val checksumSha256: String
)

/**
 * Decrypted domain representation of a Private Vault entry, materialized strictly in memory
 * while authenticated.
 */
data class VaultItem(
    val id: String,
    val title: String,
    val contentType: ContentType,
    val textContent: String,
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    val languageLabel: String? = null,
    val source: String? = null,
    val attachment: VaultAttachmentMetadata? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val pinned: Boolean
)

/**
 * Preview of a validated `.vynxvault` encrypted backup file before importing.
 */
data class VaultBackupPreview(
    val formatVersion: Int,
    val exportedAt: Long,
    val itemCount: Int,
    val attachmentCount: Int
)

/**
 * Outcome of importing an encrypted Vault backup archive.
 */
data class VaultImportResult(
    val importedItems: Int,
    val skippedDuplicates: Int,
    val importedAttachments: Int
)
