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
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.VaultItemEntity
import com.vyxorix.vynx.core.security.VaultCryptoEngine
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.VaultAttachmentMetadata
import com.vyxorix.vynx.domain.model.VaultBackupPreview
import com.vyxorix.vynx.domain.model.VaultImportResult
import com.vyxorix.vynx.domain.model.VaultItem
import com.vyxorix.vynx.domain.model.VaultLockState
import com.vyxorix.vynx.domain.repository.VaultRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKey

@Serializable
private data class EncryptedVaultPayload(
    val title: String,
    val contentType: ContentType,
    val textContent: String,
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    val languageLabel: String? = null,
    val source: String? = null,
    val blobId: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val checksumSha256: String? = null
)

@Serializable
private data class VaultBackupItemRecord(
    val id: String,
    val title: String,
    val contentType: ContentType,
    val textContent: String,
    val contentFormat: NoteFormat,
    val languageLabel: String? = null,
    val source: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val pinned: Boolean,
    val blobId: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val checksumSha256: String? = null
)

@Serializable
private data class VaultBackupBundle(
    val formatVersion: Int = 1,
    val appVersion: String,
    val exportedAt: Long,
    val items: List<VaultBackupItemRecord>,
    val attachmentsBase64: Map<String, String> = emptyMap()
)

/**
 * Room + AES-256-GCM implementation of [VaultRepository].
 * All sensitive content is stored encrypted in `vault_items` and `vault_blobs/`, strictly
 * isolated from ordinary `content_items` and `content_items_fts`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VaultRepositoryImpl(
    private val database: VynxDatabase,
    private val sessionManager: VaultSessionManager,
    private val vaultBlobsDir: File,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : VaultRepository {

    private val vaultDao = database.vaultDao()
    private val contentItemDao = database.contentItemDao()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun observeVaultItems(): Flow<List<VaultItem>> =
        sessionManager.lockState
            .flatMapLatest { lockState ->
                if (lockState != VaultLockState.UNLOCKED) {
                    flowOf(emptyList())
                } else {
                    combine(
                        vaultDao.observeAllEncrypted(),
                        sessionManager.lockState
                    ) { entities, currentLock ->
                        if (currentLock != VaultLockState.UNLOCKED) {
                            emptyList()
                        } else {
                            val dek = runCatching { sessionManager.requireUnlockedDek() }
                                .getOrNull() ?: return@combine emptyList()
                            entities.mapNotNull { entity ->
                                runCatching { decryptEntity(entity, dek) }.getOrNull()
                            }
                        }
                    }
                }
            }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override fun observeEncryptedCount(): Flow<Int> =
        vaultDao.observeCount().distinctUntilChanged()

    override suspend fun getVaultItemById(id: String): VaultItem? = withContext(dispatchers.io) {
        val dek = sessionManager.requireUnlockedDek()
        val entity = vaultDao.getEncryptedById(id) ?: return@withContext null
        decryptEntity(entity, dek)
    }

    override suspend fun saveVaultItem(
        id: String?,
        title: String,
        textContent: String,
        contentType: ContentType,
        contentFormat: NoteFormat,
        languageLabel: String?,
        pinned: Boolean
    ): VaultItem = withContext(dispatchers.io) {
        val dek = sessionManager.requireUnlockedDek()
        val now = timeProvider.nowMillis()
        val existingEntity = id?.let { vaultDao.getEncryptedById(it) }
        val existingDecrypted = existingEntity?.let { decryptEntity(it, dek) }

        val resolvedId = existingEntity?.id ?: UUID.randomUUID().toString()
        val cleanTitle = title.trim().ifEmpty {
            textContent.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(48)
                ?: "Vault item"
        }

        val payload = EncryptedVaultPayload(
            title = cleanTitle,
            contentType = contentType,
            textContent = textContent,
            contentFormat = contentFormat,
            languageLabel = languageLabel?.trim()?.takeIf { it.isNotEmpty() },
            source = existingDecrypted?.source ?: "vault",
            blobId = existingDecrypted?.attachment?.blobId,
            fileName = existingDecrypted?.attachment?.fileName,
            mimeType = existingDecrypted?.attachment?.mimeType,
            sizeBytes = existingDecrypted?.attachment?.sizeBytes,
            checksumSha256 = existingDecrypted?.attachment?.checksumSha256
        )

        val entity = encryptPayload(
            id = resolvedId,
            payload = payload,
            dek = dek,
            createdAt = existingEntity?.createdAt ?: now,
            updatedAt = now,
            lastAccessedAt = now,
            pinned = existingEntity?.pinned ?: pinned
        )
        vaultDao.upsert(entity)
        decryptEntity(entity, dek)
    }

    override suspend fun importVaultAttachment(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        title: String?
    ): VaultItem = withContext(dispatchers.io) {
        val dek = sessionManager.requireUnlockedDek()
        if (mimeType.trim().lowercase().startsWith("video/")) {
            throw IllegalArgumentException("Video files are excluded from Vynx v1 scope.")
        }
        val cleanFileName = fileName.trim().ifEmpty { "attachment" }
        val resolvedType = when {
            mimeType.lowercase().startsWith("image/") -> ContentType.IMAGE
            mimeType.lowercase().contains("pdf") || mimeType.lowercase().startsWith("text/") -> ContentType.DOCUMENT
            else -> ContentType.FILE
        }

        val itemId = UUID.randomUUID().toString()
        val blobId = UUID.randomUUID().toString()
        val checksum = VaultCryptoEngine.sha256Hex(bytes)
        writeEncryptedBlob(blobId, bytes, dek)

        val now = timeProvider.nowMillis()
        val payload = EncryptedVaultPayload(
            title = title?.trim()?.takeIf { it.isNotEmpty() } ?: cleanFileName,
            contentType = resolvedType,
            textContent = "$cleanFileName · $mimeType · ${bytes.size} bytes",
            contentFormat = NoteFormat.PLAIN,
            source = "vault_import",
            blobId = blobId,
            fileName = cleanFileName,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            checksumSha256 = checksum
        )

        val entity = encryptPayload(
            id = itemId,
            payload = payload,
            dek = dek,
            createdAt = now,
            updatedAt = now,
            lastAccessedAt = now,
            pinned = false
        )
        vaultDao.upsert(entity)
        decryptEntity(entity, dek)
    }

    override suspend fun decryptAttachmentBytes(item: VaultItem): ByteArray =
        withContext(dispatchers.io) {
            val dek = sessionManager.requireUnlockedDek()
            val attachment = item.attachment
                ?: throw IllegalArgumentException("Vault item has no encrypted attachment.")
            val blobFile = blobFileFor(attachment.blobId)
            if (!blobFile.exists()) {
                throw IllegalStateException("Encrypted attachment file is missing.")
            }
            val encryptedBytes = blobFile.readBytes()
            val plaintext = VaultCryptoEngine.decryptAesGcm(
                key = dek,
                packedCiphertext = encryptedBytes,
                associatedData = attachment.blobId.toByteArray(Charsets.UTF_8)
            )
            val actualChecksum = VaultCryptoEngine.sha256Hex(plaintext)
            if (actualChecksum != attachment.checksumSha256) {
                throw GeneralSecurityException("Attachment integrity checksum mismatch.")
            }
            plaintext
        }

    override suspend fun togglePinned(id: String, pinned: Boolean) {
        withContext(dispatchers.io) {
            sessionManager.requireUnlockedDek()
            vaultDao.updatePinned(id, pinned, timeProvider.nowMillis())
        }
    }

    override suspend fun deleteVaultItem(id: String) {
        withContext(dispatchers.io) {
            val dek = sessionManager.requireUnlockedDek()
            val entity = vaultDao.getEncryptedById(id) ?: return@withContext
            val decrypted = runCatching { decryptEntity(entity, dek) }.getOrNull()
            vaultDao.deleteById(id)
            decrypted?.attachment?.blobId?.let { blobId ->
                deleteBlobFile(blobId)
            }
        }
    }

    override suspend fun moveOrdinaryItemToVault(ordinaryItemId: String): VaultItem =
        withContext(dispatchers.io) {
            val dek = sessionManager.requireUnlockedDek()
            val now = timeProvider.nowMillis()
            val savedEntity = database.withTransaction {
                val ordinary = contentItemDao.getById(ordinaryItemId)
                    ?: throw IllegalArgumentException("Workspace item not found.")
                val payload = EncryptedVaultPayload(
                    title = ordinary.title,
                    contentType = ordinary.contentType,
                    textContent = ordinary.textContent,
                    contentFormat = ordinary.contentFormat,
                    languageLabel = ordinary.languageLabel,
                    source = ordinary.source ?: "moved_from_workspace"
                )
                val vaultEntity = encryptPayload(
                    id = UUID.randomUUID().toString(),
                    payload = payload,
                    dek = dek,
                    createdAt = ordinary.createdAt,
                    updatedAt = now,
                    lastAccessedAt = now,
                    pinned = ordinary.pinned
                )
                vaultDao.upsert(vaultEntity)
                contentItemDao.deleteById(ordinaryItemId)
                vaultEntity
            }
            decryptEntity(savedEntity, dek)
        }

    override suspend fun moveVaultItemToOrdinaryWorkspace(vaultItemId: String): String =
        withContext(dispatchers.io) {
            val dek = sessionManager.requireUnlockedDek()
            val now = timeProvider.nowMillis()
            val newId = UUID.randomUUID().toString()
            var blobToDelete: String? = null

            database.withTransaction {
                val entity = vaultDao.getEncryptedById(vaultItemId)
                    ?: throw IllegalArgumentException("Vault item not found.")
                val item = decryptEntity(entity, dek)
                if (item.attachment != null) {
                    throw IllegalArgumentException(
                        "File attachments cannot be moved directly to ordinary workspace notes."
                    )
                }
                blobToDelete = item.attachment?.blobId

                val ordinaryEntity = ContentItemEntity(
                    id = newId,
                    title = item.title,
                    contentType = item.contentType,
                    textContent = item.textContent,
                    source = item.source ?: "moved_from_vault",
                    collectionId = null,
                    createdAt = item.createdAt,
                    updatedAt = now,
                    lastAccessedAt = now,
                    pinned = item.pinned,
                    favorite = false,
                    archived = false,
                    expiresAt = null,
                    deletedAt = null,
                    protectionScope = ProtectionScope.STANDARD,
                    contentFormat = item.contentFormat,
                    languageLabel = item.languageLabel
                )
                contentItemDao.upsert(ordinaryEntity)
                vaultDao.deleteById(vaultItemId)
            }
            blobToDelete?.let { deleteBlobFile(it) }
            newId
        }

    override suspend fun exportEncryptedBackup(
        passphrase: CharArray,
        appVersion: String
    ): String = withContext(dispatchers.io) {
        val dek = sessionManager.requireUnlockedDek()
        if (passphrase.size < MIN_BACKUP_PASSPHRASE_LENGTH) {
            passphrase.fill('\u0000')
            throw IllegalArgumentException(
                "Backup passphrase must be at least $MIN_BACKUP_PASSPHRASE_LENGTH characters."
            )
        }

        try {
            val entities = vaultDao.getAllEncryptedSnapshot()
            val items = mutableListOf<VaultBackupItemRecord>()
            val attachmentsBase64 = mutableMapOf<String, String>()

            for (entity in entities) {
                val decrypted = decryptEntity(entity, dek)
                val attachment = decrypted.attachment
                if (attachment != null) {
                    val plainBytes = decryptAttachmentBytes(decrypted)
                    attachmentsBase64[attachment.blobId] =
                        Base64.getEncoder().encodeToString(plainBytes)
                }
                items += VaultBackupItemRecord(
                    id = decrypted.id,
                    title = decrypted.title,
                    contentType = decrypted.contentType,
                    textContent = decrypted.textContent,
                    contentFormat = decrypted.contentFormat,
                    languageLabel = decrypted.languageLabel,
                    source = decrypted.source,
                    createdAt = decrypted.createdAt,
                    updatedAt = decrypted.updatedAt,
                    lastAccessedAt = decrypted.lastAccessedAt,
                    pinned = decrypted.pinned,
                    blobId = attachment?.blobId,
                    fileName = attachment?.fileName,
                    mimeType = attachment?.mimeType,
                    sizeBytes = attachment?.sizeBytes,
                    checksumSha256 = attachment?.checksumSha256
                )
            }

            val bundle = VaultBackupBundle(
                formatVersion = 1,
                appVersion = appVersion,
                exportedAt = timeProvider.nowMillis(),
                items = items,
                attachmentsBase64 = attachmentsBase64
            )
            val bundleJson = json.encodeToString(VaultBackupBundle.serializer(), bundle)
            VaultCryptoEngine.encryptBackupEnvelope(passphrase, bundleJson)
        } finally {
            passphrase.fill('\u0000')
        }
    }

    override suspend fun previewEncryptedBackup(
        passphrase: CharArray,
        envelopeJson: String
    ): VaultBackupPreview = withContext(dispatchers.io) {
        sessionManager.requireUnlockedDek()
        try {
            val bundle = decryptAndValidateBundle(passphrase, envelopeJson)
            VaultBackupPreview(
                formatVersion = bundle.formatVersion,
                exportedAt = bundle.exportedAt,
                itemCount = bundle.items.size,
                attachmentCount = bundle.attachmentsBase64.size
            )
        } finally {
            passphrase.fill('\u0000')
        }
    }

    override suspend fun importEncryptedBackup(
        passphrase: CharArray,
        envelopeJson: String,
        conflictStrategy: RestoreConflictStrategy
    ): VaultImportResult = withContext(dispatchers.io) {
        val dek = sessionManager.requireUnlockedDek()
        try {
            val bundle = decryptAndValidateBundle(passphrase, envelopeJson)

            // Validate every attachment integrity checksum BEFORE mutating local Vault state.
            val decodedAttachments = mutableMapOf<String, ByteArray>()
            for (record in bundle.items) {
                val blobId = record.blobId ?: continue
                val encoded = bundle.attachmentsBase64[blobId]
                    ?: throw GeneralSecurityException("Backup is missing attachment data for $blobId.")
                val plainBytes = runCatching { Base64.getDecoder().decode(encoded) }
                    .getOrElse { throw GeneralSecurityException("Corrupted attachment data in backup.") }
                val checksum = VaultCryptoEngine.sha256Hex(plainBytes)
                if (checksum != record.checksumSha256) {
                    throw GeneralSecurityException("Backup attachment checksum mismatch for ${record.fileName}.")
                }
                decodedAttachments[blobId] = plainBytes
            }

            var importedItems = 0
            var skippedDuplicates = 0
            var importedAttachments = 0

            database.withTransaction {
                for (record in bundle.items) {
                    val existing = vaultDao.getEncryptedById(record.id)
                    if (existing != null && conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING) {
                        skippedDuplicates++
                        continue
                    }
                    val targetId = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        UUID.randomUUID().toString()
                    } else {
                        record.id
                    }
                    val sourceBlobId = record.blobId
                    val targetBlobId = if (sourceBlobId != null) {
                        val plainBytes = decodedAttachments.getValue(sourceBlobId)
                        val resolvedBlobId = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                            UUID.randomUUID().toString()
                        } else {
                            sourceBlobId
                        }
                        writeEncryptedBlob(resolvedBlobId, plainBytes, dek)
                        importedAttachments++
                        resolvedBlobId
                    } else {
                        null
                    }
                    val payload = EncryptedVaultPayload(
                        title = record.title,
                        contentType = record.contentType,
                        textContent = record.textContent,
                        contentFormat = record.contentFormat,
                        languageLabel = record.languageLabel,
                        source = record.source,
                        blobId = targetBlobId,
                        fileName = record.fileName,
                        mimeType = record.mimeType,
                        sizeBytes = record.sizeBytes,
                        checksumSha256 = record.checksumSha256
                    )
                    val entity = encryptPayload(
                        id = targetId,
                        payload = payload,
                        dek = dek,
                        createdAt = record.createdAt,
                        updatedAt = record.updatedAt,
                        lastAccessedAt = record.lastAccessedAt,
                        pinned = record.pinned
                    )
                    vaultDao.upsert(entity)
                    importedItems++
                }
            }

            VaultImportResult(
                importedItems = importedItems,
                skippedDuplicates = skippedDuplicates,
                importedAttachments = importedAttachments
            )
        } finally {
            passphrase.fill('\u0000')
        }
    }

    private fun decryptAndValidateBundle(
        passphrase: CharArray,
        envelopeJson: String
    ): VaultBackupBundle {
        val bundleJson = VaultCryptoEngine.decryptBackupEnvelope(passphrase, envelopeJson)
        val bundle = runCatching {
            json.decodeFromString(VaultBackupBundle.serializer(), bundleJson)
        }.getOrElse {
            throw GeneralSecurityException("Decrypted backup structure is invalid.")
        }
        if (bundle.formatVersion != 1) {
            throw GeneralSecurityException("Unsupported Vault backup version: ${bundle.formatVersion}.")
        }
        return bundle
    }

    private fun encryptPayload(
        id: String,
        payload: EncryptedVaultPayload,
        dek: SecretKey,
        createdAt: Long,
        updatedAt: Long,
        lastAccessedAt: Long,
        pinned: Boolean
    ): VaultItemEntity {
        val plaintext = json.encodeToString(EncryptedVaultPayload.serializer(), payload)
            .toByteArray(Charsets.UTF_8)
        val encrypted = VaultCryptoEngine.encryptAesGcm(
            key = dek,
            plaintext = plaintext,
            associatedData = id.toByteArray(Charsets.UTF_8)
        )
        return VaultItemEntity(
            id = id,
            encryptedPayload = encrypted,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastAccessedAt = lastAccessedAt,
            pinned = pinned
        )
    }

    private fun decryptEntity(entity: VaultItemEntity, dek: SecretKey): VaultItem {
        val plaintext = VaultCryptoEngine.decryptAesGcm(
            key = dek,
            packedCiphertext = entity.encryptedPayload,
            associatedData = entity.id.toByteArray(Charsets.UTF_8)
        )
        val payload = json.decodeFromString(
            EncryptedVaultPayload.serializer(),
            plaintext.toString(Charsets.UTF_8)
        )
        val attachment = if (
            payload.blobId != null &&
            payload.fileName != null &&
            payload.mimeType != null &&
            payload.sizeBytes != null &&
            payload.checksumSha256 != null
        ) {
            VaultAttachmentMetadata(
                blobId = payload.blobId,
                fileName = payload.fileName,
                mimeType = payload.mimeType,
                sizeBytes = payload.sizeBytes,
                checksumSha256 = payload.checksumSha256
            )
        } else {
            null
        }

        return VaultItem(
            id = entity.id,
            title = payload.title,
            contentType = payload.contentType,
            textContent = payload.textContent,
            contentFormat = payload.contentFormat,
            languageLabel = payload.languageLabel,
            source = payload.source,
            attachment = attachment,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            lastAccessedAt = entity.lastAccessedAt,
            pinned = entity.pinned
        )
    }

    private fun writeEncryptedBlob(blobId: String, plainBytes: ByteArray, dek: SecretKey) {
        if (!vaultBlobsDir.exists()) {
            vaultBlobsDir.mkdirs()
        }
        val encrypted = VaultCryptoEngine.encryptAesGcm(
            key = dek,
            plaintext = plainBytes,
            associatedData = blobId.toByteArray(Charsets.UTF_8)
        )
        val target = blobFileFor(blobId)
        val temp = File(vaultBlobsDir, "$blobId.enc.tmp")
        temp.writeBytes(encrypted)
        if (!temp.renameTo(target)) {
            target.writeBytes(encrypted)
            temp.delete()
        }
    }

    private fun deleteBlobFile(blobId: String) {
        val file = blobFileFor(blobId)
        if (file.exists()) {
            file.delete()
        }
    }

    private fun blobFileFor(blobId: String): File = File(vaultBlobsDir, "$blobId.enc")

    private companion object {
        const val MIN_BACKUP_PASSPHRASE_LENGTH = 6
    }
}
