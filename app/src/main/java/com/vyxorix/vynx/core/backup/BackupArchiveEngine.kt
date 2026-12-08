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

package com.vyxorix.vynx.core.backup

import com.vyxorix.vynx.core.security.VaultCryptoEngine
import com.vyxorix.vynx.core.security.wipe
import com.vyxorix.vynx.domain.model.BackupPassphraseRequiredException
import com.vyxorix.vynx.domain.model.BackupValidationException
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupCounts(
    val items: Int,
    val collections: Int,
    val tags: Int,
    val attachments: Int,
    val templates: Int,
    val workflows: Int,
    val vaultItems: Int
)

@Serializable
data class BackupManifest(
    val formatVersion: Int = BackupArchiveEngine.FORMAT_VERSION,
    val appVersion: String,
    val schemaVersion: Int,
    val createdAt: Long,
    val encrypted: Boolean,
    val includesVault: Boolean,
    val vaultStatusNote: String,
    val counts: BackupCounts,
    val entryChecksums: Map<String, String>,
    val attachmentChecksums: Map<String, String>
)

@Serializable
data class BackupCollectionRecord(
    val id: String,
    val name: String,
    val description: String,
    val parentId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val sortOrder: Int,
    val colorHex: Long? = null,
    val iconName: String? = null,
    val pinned: Boolean,
    val favorite: Boolean
)

@Serializable
data class BackupTagRecord(
    val id: String,
    val name: String,
    val colorHex: Long? = null,
    val createdAt: Long
)

@Serializable
data class BackupContentItemRecord(
    val id: String,
    val title: String,
    val contentType: ContentType,
    val textContent: String,
    val source: String? = null,
    val collectionId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean,
    val archived: Boolean,
    val expiresAt: Long? = null,
    val deletedAt: Long? = null,
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    val languageLabel: String? = null
)

@Serializable
data class BackupItemTagRecord(
    val itemId: String,
    val tagId: String
)

@Serializable
data class BackupAttachmentRecord(
    val id: String,
    val itemId: String,
    val blobFileName: String,
    val originalFileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val checksumSha256: String,
    val createdAt: Long,
    val archivePath: String
)

@Serializable
data class BackupDatabasePayload(
    val items: List<BackupContentItemRecord> = emptyList(),
    val itemTagCrossRefs: List<BackupItemTagRecord> = emptyList(),
    val attachments: List<BackupAttachmentRecord> = emptyList()
)

@Serializable
data class BackupTemplateRecord(
    val id: String,
    val name: String,
    val content: String,
    val category: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean
)

@Serializable
data class BackupWorkflowRecord(
    val id: String,
    val name: String,
    val description: String,
    val serializedSteps: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean
)

@Serializable
data class BackupAutomationsPayload(
    val templates: List<BackupTemplateRecord> = emptyList(),
    val workflows: List<BackupWorkflowRecord> = emptyList()
)

@Serializable
data class BackupPreferencesRecord(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultSortOrder: SortOrder = SortOrder.UPDATED_DESC,
    val clipboardRetentionDays: Int = 30,
    val compactViewEnabled: Boolean = false,
    val showPinnedSectionOnHome: Boolean = true,
    val showRecentSectionOnHome: Boolean = true,
    val searchHistoryEnabled: Boolean = true,
    val autoLockOnBackground: Boolean = true,
    val inactivityLockTimeoutSeconds: Int = 60,
    val secureScreenInVault: Boolean = true
)

@Serializable
data class BackupSecuritySummary(
    val vaultConfiguredOnSource: Boolean,
    val includesEncryptedVaultSection: Boolean,
    val policyNote: String
)

data class BackupBundleInput(
    val appVersion: String,
    val schemaVersion: Int,
    val createdAt: Long,
    val encrypted: Boolean,
    val collections: List<BackupCollectionRecord>,
    val tags: List<BackupTagRecord>,
    val database: BackupDatabasePayload,
    val automations: BackupAutomationsPayload,
    val preferences: BackupPreferencesRecord,
    val securitySummary: BackupSecuritySummary,
    val attachmentFiles: Map<String, ByteArray>,
    val vaultEnvelopeJson: String?,
    val vaultItemCount: Int,
    val vaultStatusNote: String
)

data class DecodedBackupBundle(
    val manifest: BackupManifest,
    val collections: List<BackupCollectionRecord>,
    val tags: List<BackupTagRecord>,
    val database: BackupDatabasePayload,
    val automations: BackupAutomationsPayload,
    val preferences: BackupPreferencesRecord?,
    val securitySummary: BackupSecuritySummary,
    val attachmentFiles: Map<String, ByteArray>,
    val vaultEnvelopeJson: String?
)

/**
 * Versioned ZIP + authenticated AES-256-GCM backup archive encoder/validator.
 */
object BackupArchiveEngine {

    const val FORMAT_VERSION: Int = 1
    const val MIN_PASSPHRASE_LENGTH: Int = 6

    private val ENVELOPE_MAGIC: ByteArray = "VYNXBAK1".toByteArray(Charsets.US_ASCII)
    private const val HEADER_BYTES: Int = 8 + 4 + 16
    private const val MIN_ENCRYPTED_BYTES: Int = HEADER_BYTES + 12 + 16
    private const val MAX_ARCHIVE_EXTRACTED_BYTES: Int = 64 * 1024 * 1024

    private const val ENTRY_MANIFEST = "manifest.json"
    private const val ENTRY_COLLECTIONS = "collections.json"
    private const val ENTRY_TAGS = "tags.json"
    private const val ENTRY_DATABASE = "database.json"
    private const val ENTRY_AUTOMATIONS = "automations.json"
    private const val ENTRY_PREFERENCES = "preferences.json"
    private const val ENTRY_SECURITY_METADATA = "security_metadata.json"
    private const val ENTRY_VAULT_ENVELOPE = "vault/vault_section.vynxvault"
    private const val ATTACHMENTS_PREFIX = "attachments/"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun isEncryptedEnvelope(bytes: ByteArray): Boolean =
        bytes.size >= ENVELOPE_MAGIC.size &&
            bytes.copyOfRange(0, ENVELOPE_MAGIC.size).contentEquals(ENVELOPE_MAGIC)

    /**
     * Packages all JSON sections, checksums, attachments, and optional encrypted Vault section
     * into a deterministic ZIP archive and optionally wraps it in an authenticated `.vynxbak` envelope.
     */
    fun encodeArchive(
        input: BackupBundleInput,
        passphrase: CharArray?,
        pbkdf2Iterations: Int = VaultCryptoEngine.DEFAULT_PBKDF2_ITERATIONS
    ): Pair<ByteArray, BackupManifest> {
        if (input.encrypted) {
            if (passphrase == null || passphrase.size < MIN_PASSPHRASE_LENGTH) {
                throw IllegalArgumentException(
                    "Encrypted backups require a passphrase of at least $MIN_PASSPHRASE_LENGTH characters."
                )
            }
        } else if (input.vaultEnvelopeJson != null) {
            throw SecurityException("Unencrypted backups cannot contain Vault records.")
        }

        val collectionsBytes = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(BackupCollectionRecord.serializer()),
            input.collections
        ).toByteArray(Charsets.UTF_8)
        val tagsBytes = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(BackupTagRecord.serializer()),
            input.tags
        ).toByteArray(Charsets.UTF_8)
        val databaseBytes = json.encodeToString(
            BackupDatabasePayload.serializer(),
            input.database
        ).toByteArray(Charsets.UTF_8)
        val automationsBytes = json.encodeToString(
            BackupAutomationsPayload.serializer(),
            input.automations
        ).toByteArray(Charsets.UTF_8)
        val preferencesBytes = json.encodeToString(
            BackupPreferencesRecord.serializer(),
            input.preferences
        ).toByteArray(Charsets.UTF_8)
        val securityBytes = json.encodeToString(
            BackupSecuritySummary.serializer(),
            input.securitySummary
        ).toByteArray(Charsets.UTF_8)

        val entryChecksums = linkedMapOf(
            ENTRY_COLLECTIONS to VaultCryptoEngine.sha256Hex(collectionsBytes),
            ENTRY_TAGS to VaultCryptoEngine.sha256Hex(tagsBytes),
            ENTRY_DATABASE to VaultCryptoEngine.sha256Hex(databaseBytes),
            ENTRY_AUTOMATIONS to VaultCryptoEngine.sha256Hex(automationsBytes),
            ENTRY_PREFERENCES to VaultCryptoEngine.sha256Hex(preferencesBytes),
            ENTRY_SECURITY_METADATA to VaultCryptoEngine.sha256Hex(securityBytes)
        )

        val vaultBytes = input.vaultEnvelopeJson?.toByteArray(Charsets.UTF_8)
        if (vaultBytes != null) {
            entryChecksums[ENTRY_VAULT_ENVELOPE] = VaultCryptoEngine.sha256Hex(vaultBytes)
        }

        val attachmentChecksums = linkedMapOf<String, String>()
        val sanitizedAttachments = linkedMapOf<String, ByteArray>()
        for ((rawPath, fileBytes) in input.attachmentFiles) {
            val normalizedPath = sanitizeZipPath(rawPath)
            require(normalizedPath.startsWith(ATTACHMENTS_PREFIX)) {
                "Invalid attachment path: $rawPath"
            }
            sanitizedAttachments[normalizedPath] = fileBytes
            attachmentChecksums[normalizedPath] = VaultCryptoEngine.sha256Hex(fileBytes)
        }

        val manifest = BackupManifest(
            formatVersion = FORMAT_VERSION,
            appVersion = input.appVersion,
            schemaVersion = input.schemaVersion,
            createdAt = input.createdAt,
            encrypted = input.encrypted,
            includesVault = vaultBytes != null,
            vaultStatusNote = input.vaultStatusNote,
            counts = BackupCounts(
                items = input.database.items.size,
                collections = input.collections.size,
                tags = input.tags.size,
                attachments = input.database.attachments.size,
                templates = input.automations.templates.size,
                workflows = input.automations.workflows.size,
                vaultItems = input.vaultItemCount
            ),
            entryChecksums = entryChecksums,
            attachmentChecksums = attachmentChecksums
        )
        val manifestBytes = json.encodeToString(BackupManifest.serializer(), manifest)
            .toByteArray(Charsets.UTF_8)

        val zipStreamOut = ByteArrayOutputStream()
        ZipOutputStream(zipStreamOut).use { zip ->
            writeZipEntry(zip, ENTRY_MANIFEST, manifestBytes)
            writeZipEntry(zip, ENTRY_COLLECTIONS, collectionsBytes)
            writeZipEntry(zip, ENTRY_TAGS, tagsBytes)
            writeZipEntry(zip, ENTRY_DATABASE, databaseBytes)
            writeZipEntry(zip, ENTRY_AUTOMATIONS, automationsBytes)
            writeZipEntry(zip, ENTRY_PREFERENCES, preferencesBytes)
            writeZipEntry(zip, ENTRY_SECURITY_METADATA, securityBytes)
            if (vaultBytes != null) {
                writeZipEntry(zip, ENTRY_VAULT_ENVELOPE, vaultBytes)
            }
            for ((path, fileBytes) in sanitizedAttachments) {
                writeZipEntry(zip, path, fileBytes)
            }
        }
        val zipBytes = zipStreamOut.toByteArray()

        val finalBytes = if (input.encrypted) {
            encryptZipBytes(zipBytes, passphrase!!, pbkdf2Iterations)
        } else {
            zipBytes
        }
        return finalBytes to manifest
    }

    /**
     * Decrypts (if encrypted) and validates manifest, JSON structures, and every SHA-256 checksum.
     */
    fun decodeAndValidateArchive(
        rawBytes: ByteArray,
        passphrase: CharArray?
    ): DecodedBackupBundle {
        if (rawBytes.isEmpty()) {
            throw BackupValidationException("Backup file is empty.")
        }

        val isEncrypted = isEncryptedEnvelope(rawBytes)
        val zipBytes = if (isEncrypted) {
            if (passphrase == null || passphrase.isEmpty()) {
                throw BackupPassphraseRequiredException()
            }
            decryptZipBytes(rawBytes, passphrase)
        } else {
            rawBytes
        }

        val entries = readZipEntriesSafely(zipBytes)
        val manifestBytes = entries[ENTRY_MANIFEST]
            ?: throw BackupValidationException("Backup is missing manifest.json.")

        val manifest = runCatching {
            json.decodeFromString(BackupManifest.serializer(), manifestBytes.toString(Charsets.UTF_8))
        }.getOrElse { err ->
            throw BackupValidationException("Backup manifest.json is malformed.", err)
        }

        if (manifest.formatVersion != FORMAT_VERSION) {
            throw BackupValidationException(
                "Unsupported backup format version (${manifest.formatVersion})."
            )
        }
        if (manifest.encrypted != isEncrypted) {
            throw BackupValidationException("Backup encryption flag mismatch.")
        }

        val requiredEntries = listOf(
            ENTRY_COLLECTIONS,
            ENTRY_TAGS,
            ENTRY_DATABASE,
            ENTRY_AUTOMATIONS,
            ENTRY_SECURITY_METADATA
        )
        for (required in requiredEntries) {
            if (!entries.containsKey(required)) {
                throw BackupValidationException("Backup archive is missing required file: $required.")
            }
            if (!manifest.entryChecksums.containsKey(required)) {
                throw BackupValidationException("Backup manifest omits checksum for: $required.")
            }
        }

        for ((entryName, expectedHash) in manifest.entryChecksums) {
            val content = entries[entryName]
                ?: throw BackupValidationException("Backup archive is missing entry: $entryName.")
            val actualHash = VaultCryptoEngine.sha256Hex(content)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                throw BackupValidationException("Checksum verification failed for $entryName.")
            }
        }

        for ((path, expectedHash) in manifest.attachmentChecksums) {
            val content = entries[path]
                ?: throw BackupValidationException("Backup archive is missing attachment: $path.")
            val actualHash = VaultCryptoEngine.sha256Hex(content)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                throw BackupValidationException("Attachment integrity mismatch for $path.")
            }
        }

        val collections = runCatching {
            json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(BackupCollectionRecord.serializer()),
                entries.getValue(ENTRY_COLLECTIONS).toString(Charsets.UTF_8)
            )
        }.getOrElse { throw BackupValidationException("Backup collections.json is corrupted.", it) }

        val tags = runCatching {
            json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(BackupTagRecord.serializer()),
                entries.getValue(ENTRY_TAGS).toString(Charsets.UTF_8)
            )
        }.getOrElse { throw BackupValidationException("Backup tags.json is corrupted.", it) }

        val database = runCatching {
            json.decodeFromString(
                BackupDatabasePayload.serializer(),
                entries.getValue(ENTRY_DATABASE).toString(Charsets.UTF_8)
            )
        }.getOrElse { throw BackupValidationException("Backup database.json is corrupted.", it) }

        val automations = runCatching {
            json.decodeFromString(
                BackupAutomationsPayload.serializer(),
                entries.getValue(ENTRY_AUTOMATIONS).toString(Charsets.UTF_8)
            )
        }.getOrElse { throw BackupValidationException("Backup automations.json is corrupted.", it) }

        val securitySummary = runCatching {
            json.decodeFromString(
                BackupSecuritySummary.serializer(),
                entries.getValue(ENTRY_SECURITY_METADATA).toString(Charsets.UTF_8)
            )
        }.getOrElse { throw BackupValidationException("Backup security_metadata.json is corrupted.", it) }

        val preferences = entries[ENTRY_PREFERENCES]?.let { bytes ->
            runCatching {
                json.decodeFromString(
                    BackupPreferencesRecord.serializer(),
                    bytes.toString(Charsets.UTF_8)
                )
            }.getOrElse { throw BackupValidationException("Backup preferences.json is corrupted.", it) }
        }

        val attachmentsMap = mutableMapOf<String, ByteArray>()
        for (attachment in database.attachments) {
            val archivePath = sanitizeZipPath(attachment.archivePath)
            val fileBytes = entries[archivePath]
                ?: throw BackupValidationException("Missing attachment payload: ${attachment.originalFileName}.")
            val actualHash = VaultCryptoEngine.sha256Hex(fileBytes)
            if (!actualHash.equals(attachment.checksumSha256, ignoreCase = true)) {
                throw BackupValidationException(
                    "Attachment checksum mismatch for ${attachment.originalFileName}."
                )
            }
            attachmentsMap[archivePath] = fileBytes
        }

        val vaultEnvelopeJson = entries[ENTRY_VAULT_ENVELOPE]?.toString(Charsets.UTF_8)
        if (manifest.includesVault) {
            if (!isEncrypted) {
                throw BackupValidationException("Vault payload cannot exist inside an unencrypted backup.")
            }
            if (vaultEnvelopeJson == null) {
                throw BackupValidationException("Backup manifest declares Vault section, but it is missing.")
            }
        }

        return DecodedBackupBundle(
            manifest = manifest,
            collections = collections,
            tags = tags,
            database = database,
            automations = automations,
            preferences = preferences,
            securitySummary = securitySummary,
            attachmentFiles = attachmentsMap,
            vaultEnvelopeJson = vaultEnvelopeJson
        )
    }

    private fun encryptZipBytes(
        zipBytes: ByteArray,
        passphrase: CharArray,
        iterations: Int
    ): ByteArray {
        val salt = VaultCryptoEngine.generateRandomSalt()
        val keyBytes = VaultCryptoEngine.deriveKeyBytes(passphrase, salt, iterations)
        return try {
            val key = VaultCryptoEngine.secretKeyFromBytes(keyBytes)
            val header = ByteBuffer.allocate(HEADER_BYTES)
                .put(ENVELOPE_MAGIC)
                .putInt(iterations)
                .put(salt)
                .array()
            val ciphertext = VaultCryptoEngine.encryptAesGcm(
                key = key,
                plaintext = zipBytes,
                associatedData = header
            )
            ByteArray(header.size + ciphertext.size).apply {
                System.arraycopy(header, 0, this, 0, header.size)
                System.arraycopy(ciphertext, 0, this, header.size, ciphertext.size)
            }
        } finally {
            keyBytes.wipe()
        }
    }

    private fun decryptZipBytes(
        encryptedBytes: ByteArray,
        passphrase: CharArray
    ): ByteArray {
        if (encryptedBytes.size < MIN_ENCRYPTED_BYTES) {
            throw BackupValidationException("Encrypted backup file is truncated or corrupted.")
        }
        val header = encryptedBytes.copyOfRange(0, HEADER_BYTES)
        val buffer = ByteBuffer.wrap(header)
        val magic = ByteArray(ENVELOPE_MAGIC.size)
        buffer.get(magic)
        if (!magic.contentEquals(ENVELOPE_MAGIC)) {
            throw BackupValidationException("Unrecognized encrypted backup header.")
        }
        val iterations = buffer.int
        if (iterations < 10_000 || iterations > 2_000_000) {
            throw BackupValidationException("Invalid backup key derivation iteration count.")
        }
        val salt = ByteArray(16)
        buffer.get(salt)
        val payload = encryptedBytes.copyOfRange(HEADER_BYTES, encryptedBytes.size)

        val keyBytes = VaultCryptoEngine.deriveKeyBytes(passphrase, salt, iterations)
        return try {
            val key = VaultCryptoEngine.secretKeyFromBytes(keyBytes)
            try {
                VaultCryptoEngine.decryptAesGcm(
                    key = key,
                    packedCiphertext = payload,
                    associatedData = header
                )
            } catch (err: GeneralSecurityException) {
                throw BackupValidationException(
                    "Incorrect backup passphrase or corrupted backup file.",
                    err
                )
            }
        } finally {
            keyBytes.wipe()
        }
    }

    private fun readZipEntriesSafely(zipBytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        var totalExtracted = 0
        var hasAnyZipEntry = false
        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                val buffer = ByteArray(8192)
                while (entry != null) {
                    hasAnyZipEntry = true
                    if (!entry.isDirectory) {
                        val safeName = sanitizeZipPath(entry.name)
                        val out = ByteArrayOutputStream()
                        var read = zis.read(buffer)
                        while (read >= 0) {
                            totalExtracted += read
                            if (totalExtracted > MAX_ARCHIVE_EXTRACTED_BYTES) {
                                throw BackupValidationException("Backup archive exceeds safe size limit.")
                            }
                            out.write(buffer, 0, read)
                            read = zis.read(buffer)
                        }
                        result[safeName] = out.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (err: BackupValidationException) {
            throw err
        } catch (err: Throwable) {
            throw BackupValidationException("Backup ZIP archive is unreadable or corrupted.", err)
        }
        if (!hasAnyZipEntry || result.isEmpty()) {
            throw BackupValidationException("File is not a valid Vynx backup archive.")
        }
        return result
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name)
        zip.putNextEntry(entry)
        zip.write(data)
        zip.closeEntry()
    }

    private fun sanitizeZipPath(rawName: String): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("/") || trimmed.contains("\\")) {
            throw BackupValidationException("Unsafe path in backup archive: $rawName")
        }
        val segments = trimmed.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            throw BackupValidationException("Unsafe path segment in backup archive: $rawName")
        }
        return trimmed
    }
}
