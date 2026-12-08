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

package com.vyxorix.vynx.domain.repository

import com.vyxorix.vynx.domain.model.BackupExportResult
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupPreview
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.RestoreResult
import java.io.InputStream
import java.io.OutputStream

/**
 * Contract for exporting, verifying, previewing, and atomically restoring VYNX backups.
 */
interface BackupRepository {

    /**
     * Generates a backup archive in memory/staging and computes exact manifest + checksums.
     * Returns raw archive bytes ready to write and immediately verify via [verifyWrittenArchive].
     */
    suspend fun buildBackupBytes(
        formatMode: BackupFormatMode,
        appVersion: String,
        includeVault: Boolean,
        passphrase: CharArray? = null
    ): Pair<ByteArray, BackupExportResult>

    /**
     * Writes backup archive bytes to [openOutput] and immediately reads back from [openInput]
     * to verify SHA-256 integrity and manifest/GCM authentication before returning success.
     */
    suspend fun exportAndVerifyBackup(
        formatMode: BackupFormatMode,
        appVersion: String,
        includeVault: Boolean,
        passphrase: CharArray? = null,
        openOutput: () -> OutputStream?,
        openInputForVerification: () -> InputStream?
    ): BackupExportResult

    /**
     * Parses and fully verifies manifest + SHA-256 checksums without mutating local database or files.
     */
    suspend fun previewBackup(
        backupBytes: ByteArray,
        passphrase: CharArray? = null
    ): BackupPreview

    /**
     * Performs staged validation + atomic database transaction + file restore.
     * Failures never partially overwrite or destroy existing user data.
     */
    suspend fun restoreBackup(
        backupBytes: ByteArray,
        passphrase: CharArray? = null,
        conflictStrategy: RestoreConflictStrategy = RestoreConflictStrategy.SKIP_EXISTING,
        applyPreferences: Boolean = false
    ): RestoreResult
}
