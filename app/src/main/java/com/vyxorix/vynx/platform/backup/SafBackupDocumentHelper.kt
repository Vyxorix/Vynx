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

package com.vyxorix.vynx.platform.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.vyxorix.vynx.domain.model.BackupExportResult
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupValidationException
import com.vyxorix.vynx.domain.repository.BackupRepository
import java.io.IOException

/**
 * Storage Access Framework helper for safe destination inspection and verified scheduled
 * tree-folder backup creation/rotation without relying on external libraries.
 */
object SafBackupDocumentHelper {

    private const val AUTO_BACKUP_PREFIX = "vynx-auto-backup-"
    private const val AUTO_BACKUP_SUFFIX = ".zip"
    private const val MAX_RETAINED_AUTO_BACKUPS = 3

    fun hasPersistedTreeReadWritePermission(context: Context, treeUriString: String): Boolean {
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == uri && perm.isReadPermission && perm.isWritePermission
        }
    }

    fun takePersistableTreePermission(context: Context, treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }

    fun resolveTreeDisplayName(context: Context, treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (docId != null) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return treeUri.lastPathSegment?.substringAfterLast(':') ?: "Selected backup folder"
    }

    /**
     * Checks whether a user-picked existing SAF document already contains non-empty data.
     */
    fun hasExistingContent(context: Context, documentUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(documentUri, "r")?.use { afd ->
                afd.length > 0L
            } ?: false
        }.getOrDefault(false)
    }

    /**
     * Writes and read-back verifies a timestamped workspace backup inside [treeUri],
     * rotating older auto-backup files only AFTER verification succeeds.
     */
    suspend fun writeVerifiedAutoBackupToTree(
        context: Context,
        treeUri: Uri,
        timestampMillis: Long,
        appVersion: String,
        backupRepository: BackupRepository
    ): BackupExportResult {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val fileName = "${AUTO_BACKUP_PREFIX}$timestampMillis$AUTO_BACKUP_SUFFIX"

        val createdUri = DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            "application/zip",
            fileName
        ) ?: throw IOException("Unable to create backup file inside selected folder.")

        return try {
            val result = backupRepository.exportAndVerifyBackup(
                formatMode = BackupFormatMode.WORKSPACE_ZIP,
                appVersion = appVersion,
                includeVault = false,
                passphrase = null,
                openOutput = { resolver.openOutputStream(createdUri, "wt") },
                openInputForVerification = { resolver.openInputStream(createdUri) }
            )
            if (!result.verified) {
                throw BackupValidationException("Backup verification did not complete.")
            }
            pruneOldAutoBackups(context, treeUri, createdUri)
            result
        } catch (t: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw t
        }
    }

    private fun pruneOldAutoBackups(
        context: Context,
        treeUri: Uri,
        newestUri: Uri
    ) {
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val existingAutoFiles = mutableListOf<Pair<String, Long>>()
        runCatching {
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val modified = cursor.getLong(2)
                    if (name.startsWith(AUTO_BACKUP_PREFIX) && name.endsWith(AUTO_BACKUP_SUFFIX)) {
                        existingAutoFiles += docId to modified
                    }
                }
            }
        }

        if (existingAutoFiles.size <= MAX_RETAINED_AUTO_BACKUPS) return

        val newestDocId = runCatching { DocumentsContract.getDocumentId(newestUri) }.getOrNull()
        val toDelete = existingAutoFiles
            .sortedByDescending { it.second }
            .drop(MAX_RETAINED_AUTO_BACKUPS)
            .filter { it.first != newestDocId }

        for ((docId, _) in toDelete) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
        }
    }
}
