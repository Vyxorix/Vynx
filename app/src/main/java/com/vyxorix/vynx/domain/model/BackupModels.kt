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
 * Backup archive container options.
 */
enum class BackupFormatMode(val label: String, val extension: String) {
    ENCRYPTED_FULL("Encrypted Backup (.vynxbak)", ".vynxbak"),
    WORKSPACE_ZIP("Workspace ZIP (.zip)", ".zip")
}

/**
 * Conflict resolution strategies applied during restore.
 */
enum class RestoreConflictStrategy(val label: String, val description: String) {
    SKIP_EXISTING(
        label = "Skip existing",
        description = "Keep existing local items untouched and import only missing records."
    ),
    OVERWRITE_EXISTING(
        label = "Replace matching",
        description = "Update matching items/collections in place with backup versions."
    ),
    KEEP_BOTH(
        label = "Keep both",
        description = "Keep existing local records and import conflicting records as duplicates."
    )
}

/**
 * Verified summary returned after writing and reading back a backup destination.
 */
data class BackupExportResult(
    val formatMode: BackupFormatMode,
    val byteCount: Long,
    val itemCount: Int,
    val collectionCount: Int,
    val tagCount: Int,
    val attachmentCount: Int,
    val templateCount: Int,
    val workflowCount: Int,
    val vaultItemCount: Int,
    val vaultIncluded: Boolean,
    val vaultStatusNote: String,
    val verified: Boolean,
    val sha256Hex: String
)

/**
 * Safe non-mutating preview inspected from a backup archive after full checksum validation.
 */
data class BackupPreview(
    val formatVersion: Int,
    val appVersion: String,
    val schemaVersion: Int,
    val createdAt: Long,
    val encrypted: Boolean,
    val includesVault: Boolean,
    val vaultStatusNote: String,
    val totalItems: Int,
    val conflictingItems: Int,
    val totalCollections: Int,
    val conflictingCollections: Int,
    val totalTags: Int,
    val conflictingTags: Int,
    val totalAttachments: Int,
    val totalTemplates: Int,
    val conflictingTemplates: Int,
    val totalWorkflows: Int,
    val conflictingWorkflows: Int,
    val totalVaultItems: Int,
    val conflictingVaultItems: Int,
    val canRestoreVault: Boolean,
    val checksumVerified: Boolean,
    val verifiedEntryCount: Int
)

/**
 * Outcome of executing an atomic/staged backup restore.
 */
data class RestoreResult(
    val restoredItems: Int,
    val skippedItems: Int,
    val restoredCollections: Int,
    val restoredTags: Int,
    val restoredAttachments: Int,
    val restoredTemplates: Int,
    val restoredWorkflows: Int,
    val restoredVaultItems: Int,
    val vaultSkippedBecauseLocked: Boolean,
    val preferencesApplied: Boolean
)

/**
 * Thrown when inspecting or restoring an encrypted `.vynxbak` archive without a passphrase.
 */
class BackupPassphraseRequiredException(
    message: String = "This backup is encrypted. Enter its passphrase to continue."
) : Exception(message)

/**
 * Thrown when backup structure, version, manifest, or checksum integrity checks fail.
 */
class BackupValidationException(message: String, cause: Throwable? = null) : Exception(message, cause)
