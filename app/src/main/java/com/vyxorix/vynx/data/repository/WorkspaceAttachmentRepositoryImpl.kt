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

package com.vyxorix.vynx.data.repository

import androidx.room.withTransaction
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.database.entity.AttachmentEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.security.VaultCryptoEngine
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.WorkspaceAttachment
import com.vyxorix.vynx.domain.repository.WorkspaceAttachmentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Room + internal-storage implementation for workspace attachments.
 * Rejects video files per v1 product boundaries and stores integrity checksums per file.
 */
class WorkspaceAttachmentRepositoryImpl(
    private val database: VynxDatabase,
    private val attachmentsDir: File,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : WorkspaceAttachmentRepository {

    private val attachmentDao = database.attachmentDao()
    private val contentItemDao = database.contentItemDao()

    override fun observeAttachmentsForItem(itemId: String): Flow<List<WorkspaceAttachment>> =
        attachmentDao.observeForItem(itemId)
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override suspend fun getAttachmentsForItem(itemId: String): List<WorkspaceAttachment> =
        withContext(dispatchers.io) {
            attachmentDao.getForItem(itemId).map { it.toDomain() }
        }

    override suspend fun attachBytesToItem(
        itemId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): WorkspaceAttachment = withContext(dispatchers.io) {
        validateSupportedAttachment(mimeType, bytes.size)
        val item = contentItemDao.getById(itemId)
            ?: throw IllegalArgumentException("Target workspace item not found.")
        require(item.protectionScope == ProtectionScope.STANDARD) {
            "Use Vault repository for encrypted Vault attachments."
        }

        val attachmentId = UUID.randomUUID().toString()
        val safeName = sanitizeFileName(fileName)
        val blobFileName = "${attachmentId}_$safeName"
        val checksum = VaultCryptoEngine.sha256Hex(bytes)
        val now = timeProvider.nowMillis()

        if (!attachmentsDir.exists()) {
            attachmentsDir.mkdirs()
        }
        val targetFile = File(attachmentsDir, blobFileName)
        writeFileAtomically(targetFile, bytes)

        val entity = AttachmentEntity(
            id = attachmentId,
            itemId = itemId,
            blobFileName = blobFileName,
            originalFileName = safeName,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = bytes.size.toLong(),
            checksumSha256 = checksum,
            createdAt = now
        )
        try {
            attachmentDao.upsert(entity)
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        }
        entity.toDomain()
    }

    override suspend fun attachStreamToItem(
        itemId: String,
        fileName: String,
        mimeType: String,
        inputStream: InputStream
    ): WorkspaceAttachment = withContext(dispatchers.io) {
        val bytes = inputStream.use { it.readBytes() }
        attachBytesToItem(itemId, fileName, mimeType, bytes)
    }

    override suspend fun saveSharedFileAsNewItem(
        title: String?,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        collectionId: String?
    ): String = withContext(dispatchers.io) {
        validateSupportedAttachment(mimeType, bytes.size)
        val safeName = sanitizeFileName(fileName)
        val itemId = UUID.randomUUID().toString()
        val attachmentId = UUID.randomUUID().toString()
        val blobFileName = "${attachmentId}_$safeName"
        val checksum = VaultCryptoEngine.sha256Hex(bytes)
        val now = timeProvider.nowMillis()

        val resolvedType = when {
            mimeType.lowercase().startsWith("image/") -> ContentType.IMAGE
            mimeType.lowercase().contains("pdf") || mimeType.lowercase().startsWith("text/") -> ContentType.DOCUMENT
            else -> ContentType.FILE
        }
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: safeName

        if (!attachmentsDir.exists()) {
            attachmentsDir.mkdirs()
        }
        val targetFile = File(attachmentsDir, blobFileName)
        writeFileAtomically(targetFile, bytes)

        try {
            database.withTransaction {
                contentItemDao.upsert(
                    ContentItemEntity(
                        id = itemId,
                        title = cleanTitle,
                        contentType = resolvedType,
                        textContent = "$safeName (${formatByteSize(bytes.size.toLong())})",
                        source = "share_sheet",
                        collectionId = collectionId,
                        createdAt = now,
                        updatedAt = now,
                        lastAccessedAt = now,
                        pinned = false,
                        favorite = false,
                        archived = false,
                        expiresAt = null,
                        deletedAt = null,
                        protectionScope = ProtectionScope.STANDARD,
                        contentFormat = NoteFormat.PLAIN,
                        languageLabel = null
                    )
                )
                attachmentDao.upsert(
                    AttachmentEntity(
                        id = attachmentId,
                        itemId = itemId,
                        blobFileName = blobFileName,
                        originalFileName = safeName,
                        mimeType = mimeType.ifBlank { "application/octet-stream" },
                        sizeBytes = bytes.size.toLong(),
                        checksumSha256 = checksum,
                        createdAt = now
                    )
                )
            }
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        }
        itemId
    }

    override suspend fun removeAttachment(attachmentId: String): Unit = withContext(dispatchers.io) {
        val existing = attachmentDao.getById(attachmentId) ?: return@withContext
        attachmentDao.deleteById(attachmentId)
        val file = File(attachmentsDir, existing.blobFileName)
        if (file.exists()) {
            file.delete()
        }
    }

    override fun resolveAttachmentFile(attachment: WorkspaceAttachment): File =
        File(attachmentsDir, attachment.blobFileName)

    private fun validateSupportedAttachment(mimeType: String, sizeBytes: Int) {
        if (mimeType.lowercase().startsWith("video/")) {
            throw IllegalArgumentException("Video files are not supported in Vynx v1.")
        }
        if (sizeBytes > MAX_ATTACHMENT_BYTES) {
            throw IllegalArgumentException("Attachment exceeds maximum size of 16 MB.")
        }
    }

    private fun writeFileAtomically(targetFile: File, bytes: ByteArray) {
        val temp = File(targetFile.parentFile, "${targetFile.name}.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(targetFile)) {
            targetFile.writeBytes(bytes)
            temp.delete()
        }
    }

    private fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace('/', '_')
            .replace('\\', '_')
            .replace("..", "_")
        return cleaned.ifBlank { "attachment.bin" }
    }

    private fun formatByteSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    companion object {
        const val MAX_ATTACHMENT_BYTES: Int = 16 * 1024 * 1024
    }
}

private fun AttachmentEntity.toDomain(): WorkspaceAttachment = WorkspaceAttachment(
    id = id,
    itemId = itemId,
    blobFileName = blobFileName,
    originalFileName = originalFileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    checksumSha256 = checksumSha256,
    createdAt = createdAt
)
