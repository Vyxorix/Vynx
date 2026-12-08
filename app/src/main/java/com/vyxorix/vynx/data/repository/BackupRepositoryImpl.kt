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
import com.vyxorix.vynx.core.backup.BackupArchiveEngine
import com.vyxorix.vynx.core.backup.BackupAttachmentRecord
import com.vyxorix.vynx.core.backup.BackupAutomationsPayload
import com.vyxorix.vynx.core.backup.BackupBundleInput
import com.vyxorix.vynx.core.backup.BackupCollectionRecord
import com.vyxorix.vynx.core.backup.BackupContentItemRecord
import com.vyxorix.vynx.core.backup.BackupDatabasePayload
import com.vyxorix.vynx.core.backup.BackupItemTagRecord
import com.vyxorix.vynx.core.backup.BackupPreferencesRecord
import com.vyxorix.vynx.core.backup.BackupSecuritySummary
import com.vyxorix.vynx.core.backup.BackupTagRecord
import com.vyxorix.vynx.core.backup.BackupTemplateRecord
import com.vyxorix.vynx.core.backup.BackupWorkflowRecord
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.database.entity.AttachmentEntity
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import com.vyxorix.vynx.core.database.entity.TemplateEntity
import com.vyxorix.vynx.core.database.entity.WorkflowEntity
import com.vyxorix.vynx.core.security.VaultCryptoEngine
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.BackupExportResult
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupPreview
import com.vyxorix.vynx.domain.model.BackupValidationException
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.RestoreResult
import com.vyxorix.vynx.domain.repository.BackupRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.VaultRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Room + internal-storage implementation of [BackupRepository].
 * Handles authenticated `.vynxbak` and workspace `.zip` exports, read-back verification,
 * non-mutating previews, and staged atomic restores that preserve existing data on failure.
 */
class BackupRepositoryImpl(
    private val database: VynxDatabase,
    private val attachmentsDir: File,
    private val preferencesRepository: UserPreferencesRepository,
    private val vaultSessionManager: VaultSessionManager,
    private val vaultRepository: VaultRepository,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    private val pbkdf2Iterations: Int = VaultCryptoEngine.DEFAULT_PBKDF2_ITERATIONS,
    private val onWorkspaceMutated: () -> Unit = {}
) : BackupRepository {

    private val contentItemDao = database.contentItemDao()
    private val collectionDao = database.collectionDao()
    private val tagDao = database.tagDao()
    private val automationDao = database.automationDao()
    private val attachmentDao = database.attachmentDao()
    private val vaultDao = database.vaultDao()

    override suspend fun buildBackupBytes(
        formatMode: BackupFormatMode,
        appVersion: String,
        includeVault: Boolean,
        passphrase: CharArray?
    ): Pair<ByteArray, BackupExportResult> = withContext(dispatchers.io) {
        val buildPassphrase = passphrase?.copyOf()
        val vaultPassphrase = passphrase?.copyOf()
        try {
            val collections = collectionDao.getAllSnapshot().map { it.toBackupRecord() }
            val tags = tagDao.getAllTagsSnapshot().map { it.toBackupRecord() }
            val items = contentItemDao.getAllStandardSnapshot().map { it.toBackupRecord() }
            val standardIds = items.mapTo(HashSet(items.size)) { it.id }
            val crossRefs = tagDao.getAllCrossRefsSnapshot()
                .filter { it.itemId in standardIds }
                .map { BackupItemTagRecord(itemId = it.itemId, tagId = it.tagId) }

            val attachmentRecords = mutableListOf<BackupAttachmentRecord>()
            val attachmentFiles = linkedMapOf<String, ByteArray>()
            for (entity in attachmentDao.getAllSnapshot()) {
                if (entity.itemId !in standardIds) continue
                val file = File(attachmentsDir, entity.blobFileName)
                if (!file.exists()) {
                    throw BackupValidationException(
                        "Missing workspace attachment file on disk: ${entity.originalFileName}."
                    )
                }
                val bytes = file.readBytes()
                val actualChecksum = VaultCryptoEngine.sha256Hex(bytes)
                if (!actualChecksum.equals(entity.checksumSha256, ignoreCase = true)) {
                    throw BackupValidationException(
                        "Workspace attachment corrupted on disk: ${entity.originalFileName}."
                    )
                }
                val archivePath = "attachments/${entity.blobFileName}"
                attachmentFiles[archivePath] = bytes
                attachmentRecords += BackupAttachmentRecord(
                    id = entity.id,
                    itemId = entity.itemId,
                    blobFileName = entity.blobFileName,
                    originalFileName = entity.originalFileName,
                    mimeType = entity.mimeType,
                    sizeBytes = entity.sizeBytes,
                    checksumSha256 = entity.checksumSha256,
                    createdAt = entity.createdAt,
                    archivePath = archivePath
                )
            }

            val templates = automationDao.getAllTemplatesSnapshot().map { it.toBackupRecord() }
            val workflows = automationDao.getAllWorkflowsSnapshot().map { it.toBackupRecord() }
            val prefs = preferencesRepository.userPreferences.first()
            val prefsRecord = BackupPreferencesRecord(
                themeMode = prefs.themeMode,
                defaultSortOrder = prefs.defaultSortOrder,
                clipboardRetentionDays = prefs.clipboardRetentionDays,
                compactViewEnabled = prefs.compactViewEnabled,
                showPinnedSectionOnHome = prefs.showPinnedSectionOnHome,
                showRecentSectionOnHome = prefs.showRecentSectionOnHome,
                searchHistoryEnabled = prefs.searchHistoryEnabled,
                autoLockOnBackground = prefs.autoLockOnBackground,
                inactivityLockTimeoutSeconds = prefs.inactivityLockTimeoutSeconds,
                secureScreenInVault = prefs.secureScreenInVault
            )

            val localVaultCount = vaultDao.getAllEncryptedSnapshot().size
            val vaultConfigured = vaultSessionManager.isConfigured
            var vaultEnvelopeJson: String? = null
            var includedVaultCount = 0
            val vaultStatusNote: String

            when {
                formatMode == BackupFormatMode.WORKSPACE_ZIP -> {
                    vaultStatusNote = if (localVaultCount > 0) {
                        "Private Vault items ($localVaultCount) excluded to protect privacy in unencrypted ZIP."
                    } else {
                        "No Private Vault items included in unencrypted ZIP."
                    }
                }
                !includeVault -> {
                    vaultStatusNote = "Private Vault export unchecked by user."
                }
                !vaultConfigured -> {
                    vaultStatusNote = "Private Vault not configured on source device."
                }
                !vaultSessionManager.isUnlocked -> {
                    vaultStatusNote = "Private Vault was locked during export; $localVaultCount Vault items kept protected on device."
                }
                vaultPassphrase == null -> {
                    vaultStatusNote = "Backup passphrase required for Vault export."
                }
                else -> {
                    vaultEnvelopeJson = vaultRepository.exportEncryptedBackup(vaultPassphrase, appVersion)
                    includedVaultCount = localVaultCount
                    vaultStatusNote = "Included $includedVaultCount encrypted Private Vault records."
                }
            }

            val isEncrypted = formatMode == BackupFormatMode.ENCRYPTED_FULL
            val input = BackupBundleInput(
                appVersion = appVersion,
                schemaVersion = 6,
                createdAt = timeProvider.nowMillis(),
                encrypted = isEncrypted,
                collections = collections,
                tags = tags,
                database = BackupDatabasePayload(
                    items = items,
                    itemTagCrossRefs = crossRefs,
                    attachments = attachmentRecords
                ),
                automations = BackupAutomationsPayload(
                    templates = templates,
                    workflows = workflows
                ),
                preferences = prefsRecord,
                securitySummary = BackupSecuritySummary(
                    vaultConfiguredOnSource = vaultConfigured,
                    includesEncryptedVaultSection = vaultEnvelopeJson != null,
                    policyNote = vaultStatusNote
                ),
                attachmentFiles = attachmentFiles,
                vaultEnvelopeJson = vaultEnvelopeJson,
                vaultItemCount = includedVaultCount,
                vaultStatusNote = vaultStatusNote
            )

            val (archiveBytes, manifest) = BackupArchiveEngine.encodeArchive(
                input = input,
                passphrase = buildPassphrase,
                pbkdf2Iterations = pbkdf2Iterations
            )
            val result = BackupExportResult(
                formatMode = formatMode,
                byteCount = archiveBytes.size.toLong(),
                itemCount = manifest.counts.items,
                collectionCount = manifest.counts.collections,
                tagCount = manifest.counts.tags,
                attachmentCount = manifest.counts.attachments,
                templateCount = manifest.counts.templates,
                workflowCount = manifest.counts.workflows,
                vaultItemCount = manifest.counts.vaultItems,
                vaultIncluded = manifest.includesVault,
                vaultStatusNote = manifest.vaultStatusNote,
                verified = false,
                sha256Hex = VaultCryptoEngine.sha256Hex(archiveBytes)
            )
            archiveBytes to result
        } finally {
            passphrase?.fill('\u0000')
            buildPassphrase?.fill('\u0000')
            vaultPassphrase?.fill('\u0000')
        }
    }

    override suspend fun exportAndVerifyBackup(
        formatMode: BackupFormatMode,
        appVersion: String,
        includeVault: Boolean,
        passphrase: CharArray?,
        openOutput: () -> OutputStream?,
        openInputForVerification: () -> InputStream?
    ): BackupExportResult = withContext(dispatchers.io) {
        val buildPassphrase = passphrase?.copyOf()
        val verifyPassphrase = passphrase?.copyOf()
        try {
            val (archiveBytes, unverifiedResult) = buildBackupBytes(
                formatMode = formatMode,
                appVersion = appVersion,
                includeVault = includeVault,
                passphrase = buildPassphrase
            )

            val outStream = openOutput()
                ?: throw BackupValidationException("Unable to open destination file for writing backup.")
            outStream.use { stream ->
                stream.write(archiveBytes)
                stream.flush()
            }

            // Read back from destination and verify SHA-256 + archive integrity before claiming success.
            val verifyStream = openInputForVerification()
                ?: throw BackupValidationException("Backup written, but destination could not be reopened for verification.")
            val readBackBytes = verifyStream.use { it.readBytes() }
            val readBackHash = VaultCryptoEngine.sha256Hex(readBackBytes)
            if (readBackBytes.size != archiveBytes.size || readBackHash != unverifiedResult.sha256Hex) {
                throw BackupValidationException(
                    "Backup verification failed: written file bytes did not match exported archive."
                )
            }
            BackupArchiveEngine.decodeAndValidateArchive(readBackBytes, verifyPassphrase)

            unverifiedResult.copy(verified = true)
        } finally {
            passphrase?.fill('\u0000')
            buildPassphrase?.fill('\u0000')
            verifyPassphrase?.fill('\u0000')
        }
    }

    override suspend fun previewBackup(
        backupBytes: ByteArray,
        passphrase: CharArray?
    ): BackupPreview = withContext(dispatchers.io) {
        val decodePassphrase = passphrase?.copyOf()
        try {
            val decoded = BackupArchiveEngine.decodeAndValidateArchive(backupBytes, decodePassphrase)

            val existingItemIds = contentItemDao.getAllStandardSnapshot().mapTo(HashSet()) { it.id }
            val existingCollectionIds = collectionDao.getAllSnapshot().mapTo(HashSet()) { it.id }
            val existingTagNames = tagDao.getAllTagsSnapshot().mapTo(HashSet()) { it.name.lowercase() }
            val existingTemplateIds = automationDao.getAllTemplatesSnapshot().mapTo(HashSet()) { it.id }
            val existingWorkflowIds = automationDao.getAllWorkflowsSnapshot().mapTo(HashSet()) { it.id }
            val existingVaultCount = if (decoded.manifest.includesVault) {
                vaultDao.getAllEncryptedSnapshot().size
            } else {
                0
            }

            BackupPreview(
                formatVersion = decoded.manifest.formatVersion,
                appVersion = decoded.manifest.appVersion,
                schemaVersion = decoded.manifest.schemaVersion,
                createdAt = decoded.manifest.createdAt,
                encrypted = decoded.manifest.encrypted,
                includesVault = decoded.manifest.includesVault,
                vaultStatusNote = decoded.manifest.vaultStatusNote,
                totalItems = decoded.database.items.size,
                conflictingItems = decoded.database.items.count { it.id in existingItemIds },
                totalCollections = decoded.collections.size,
                conflictingCollections = decoded.collections.count { it.id in existingCollectionIds },
                totalTags = decoded.tags.size,
                conflictingTags = decoded.tags.count { it.name.lowercase() in existingTagNames },
                totalAttachments = decoded.database.attachments.size,
                totalTemplates = decoded.automations.templates.size,
                conflictingTemplates = decoded.automations.templates.count { it.id in existingTemplateIds },
                totalWorkflows = decoded.automations.workflows.size,
                conflictingWorkflows = decoded.automations.workflows.count { it.id in existingWorkflowIds },
                totalVaultItems = decoded.manifest.counts.vaultItems,
                conflictingVaultItems = if (decoded.manifest.includesVault) existingVaultCount else 0,
                canRestoreVault = !decoded.manifest.includesVault || vaultSessionManager.isUnlocked,
                checksumVerified = true,
                verifiedEntryCount = decoded.manifest.entryChecksums.size + decoded.manifest.attachmentChecksums.size
            )
        } finally {
            passphrase?.fill('\u0000')
            decodePassphrase?.fill('\u0000')
        }
    }

    override suspend fun restoreBackup(
        backupBytes: ByteArray,
        passphrase: CharArray?,
        conflictStrategy: RestoreConflictStrategy,
        applyPreferences: Boolean
    ): RestoreResult = withContext(dispatchers.io) {
        val decodePassphrase = passphrase?.copyOf()
        val vaultPassphrase = passphrase?.copyOf()
        val stagingDir = File(
            attachmentsDir.parentFile ?: attachmentsDir,
            "restore_staging_${UUID.randomUUID()}"
        )
        val createdLiveFiles = mutableListOf<File>()
        val staleLiveFilesToRemove = mutableListOf<File>()

        try {
            val decoded = BackupArchiveEngine.decodeAndValidateArchive(backupBytes, decodePassphrase)

            // Stage and checksum-verify all attachments into temporary directory BEFORE mutating live state.
            if (decoded.attachmentFiles.isNotEmpty() && !stagingDir.exists()) {
                stagingDir.mkdirs()
            }
            val stagedAttachmentsById = mutableMapOf<String, File>()
            for (attachment in decoded.database.attachments) {
                val bytes = decoded.attachmentFiles[attachment.archivePath]
                    ?: throw BackupValidationException("Backup attachment payload missing: ${attachment.originalFileName}")
                val actualHash = VaultCryptoEngine.sha256Hex(bytes)
                if (!actualHash.equals(attachment.checksumSha256, ignoreCase = true)) {
                    throw BackupValidationException("Attachment integrity check failed for ${attachment.originalFileName}")
                }
                val stagedFile = File(stagingDir, "${attachment.id}.staged")
                stagedFile.writeBytes(bytes)
                stagedAttachmentsById[attachment.id] = stagedFile
            }

            if (decoded.database.attachments.isNotEmpty() && !attachmentsDir.exists()) {
                attachmentsDir.mkdirs()
            }

            var restoredCollections = 0
            var restoredTags = 0
            var restoredItems = 0
            var skippedItems = 0
            var restoredAttachments = 0
            var restoredTemplates = 0
            var restoredWorkflows = 0

            val collectionIdMap = mutableMapOf<String, String>()
            val tagIdMap = mutableMapOf<String, String>()
            val itemIdMap = mutableMapOf<String, String>()

            database.withTransaction {
                // 1. Restore collections topologically (parents first)
                val existingCollectionsById = collectionDao.getAllSnapshot().associateBy { it.id }
                val sortedCollections = sortCollectionsTopologically(decoded.collections)
                val validCollectionIds = existingCollectionsById.keys.toMutableSet()

                for (col in sortedCollections) {
                    val existing = existingCollectionsById[col.id]
                    val targetId = when {
                        existing == null -> col.id
                        conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING -> {
                            collectionIdMap[col.id] = col.id
                            continue
                        }
                        conflictStrategy == RestoreConflictStrategy.OVERWRITE_EXISTING -> col.id
                        else -> UUID.randomUUID().toString()
                    }
                    collectionIdMap[col.id] = targetId

                    val mappedParent = col.parentId?.let { origParent ->
                        collectionIdMap[origParent] ?: origParent
                    }?.takeIf { it in validCollectionIds && it != targetId }

                    val resolvedName = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        "${col.name} (Restored)"
                    } else {
                        col.name
                    }
                    collectionDao.upsert(
                        CollectionEntity(
                            id = targetId,
                            name = resolvedName,
                            description = col.description,
                            parentId = mappedParent,
                            createdAt = col.createdAt,
                            updatedAt = col.updatedAt,
                            sortOrder = col.sortOrder,
                            colorHex = col.colorHex,
                            iconName = col.iconName,
                            pinned = col.pinned,
                            favorite = col.favorite
                        )
                    )
                    validCollectionIds += targetId
                    restoredCollections++
                }

                // 2. Restore tags resolving unique name constraints safely
                for (tag in decoded.tags) {
                    val existingByName = tagDao.findByNameIgnoreCase(tag.name)
                    if (existingByName != null) {
                        tagIdMap[tag.id] = existingByName.id
                    } else {
                        val candidateId = tag.id
                        tagDao.upsert(
                            TagEntity(
                                id = candidateId,
                                name = tag.name,
                                colorHex = tag.colorHex,
                                createdAt = tag.createdAt
                            )
                        )
                        tagIdMap[tag.id] = candidateId
                        restoredTags++
                    }
                }

                // 3. Restore standard workspace items + stage live attachment files atomically
                val currentCollectionIds = collectionDao.getAllSnapshot().mapTo(HashSet()) { it.id }
                for (item in decoded.database.items) {
                    val existing = contentItemDao.getById(item.id)
                    if (existing != null && conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING) {
                        itemIdMap[item.id] = item.id
                        skippedItems++
                        continue
                    }
                    val targetId = when {
                        existing == null -> item.id
                        conflictStrategy == RestoreConflictStrategy.OVERWRITE_EXISTING -> item.id
                        else -> UUID.randomUUID().toString()
                    }
                    itemIdMap[item.id] = targetId

                    val mappedCollectionId = item.collectionId
                        ?.let { collectionIdMap[it] ?: it }
                        ?.takeIf { it in currentCollectionIds }

                    val resolvedTitle = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        "${item.title} (Restored)"
                    } else {
                        item.title
                    }

                    contentItemDao.upsert(
                        ContentItemEntity(
                            id = targetId,
                            title = resolvedTitle,
                            contentType = item.contentType,
                            textContent = item.textContent,
                            source = item.source,
                            collectionId = mappedCollectionId,
                            createdAt = item.createdAt,
                            updatedAt = item.updatedAt,
                            lastAccessedAt = item.lastAccessedAt,
                            pinned = item.pinned,
                            favorite = item.favorite,
                            archived = item.archived,
                            expiresAt = item.expiresAt,
                            deletedAt = item.deletedAt,
                            protectionScope = ProtectionScope.STANDARD,
                            contentFormat = item.contentFormat,
                            languageLabel = item.languageLabel
                        )
                    )
                    restoredItems++
                }

                // 4. Restore item-tag links for restored items
                val restoredTargetItemIds = itemIdMap.values.toSet()
                for (xref in decoded.database.itemTagCrossRefs) {
                    val mappedItemId = itemIdMap[xref.itemId] ?: continue
                    val mappedTagId = tagIdMap[xref.tagId] ?: continue
                    if (mappedItemId in restoredTargetItemIds) {
                        tagDao.insertCrossRef(
                            ItemTagCrossRefEntity(itemId = mappedItemId, tagId = mappedTagId)
                        )
                    }
                }

                // 5. Restore workspace attachments & copy staged bytes into live attachmentsDir
                for (att in decoded.database.attachments) {
                    val mappedItemId = itemIdMap[att.itemId] ?: continue
                    val existingItem = contentItemDao.getById(att.itemId)
                    if (existingItem != null &&
                        mappedItemId == att.itemId &&
                        conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING &&
                        attachmentDao.getById(att.id) != null
                    ) {
                        continue
                    }

                    val existingAtt = attachmentDao.getById(att.id)
                    if (existingAtt != null && conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING) {
                        continue
                    }

                    val targetAttId = if (existingAtt != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        UUID.randomUUID().toString()
                    } else {
                        att.id
                    }
                    val targetBlobFileName = "${targetAttId}_${att.originalFileName}"
                    val targetFile = File(attachmentsDir, targetBlobFileName)
                    val stagedFile = stagedAttachmentsById.getValue(att.id)

                    if (existingAtt != null &&
                        conflictStrategy == RestoreConflictStrategy.OVERWRITE_EXISTING &&
                        existingAtt.blobFileName != targetBlobFileName
                    ) {
                        staleLiveFilesToRemove += File(attachmentsDir, existingAtt.blobFileName)
                    }

                    stagedFile.copyTo(targetFile, overwrite = true)
                    createdLiveFiles += targetFile

                    attachmentDao.upsert(
                        AttachmentEntity(
                            id = targetAttId,
                            itemId = mappedItemId,
                            blobFileName = targetBlobFileName,
                            originalFileName = att.originalFileName,
                            mimeType = att.mimeType,
                            sizeBytes = att.sizeBytes,
                            checksumSha256 = att.checksumSha256,
                            createdAt = att.createdAt
                        )
                    )
                    restoredAttachments++
                }

                // 6. Restore templates & workflows
                for (tpl in decoded.automations.templates) {
                    val existing = automationDao.getTemplateById(tpl.id)
                    if (existing != null && conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING) {
                        continue
                    }
                    val targetId = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        UUID.randomUUID().toString()
                    } else {
                        tpl.id
                    }
                    val targetName = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        "${tpl.name} (Restored)"
                    } else {
                        tpl.name
                    }
                    automationDao.upsertTemplate(
                        TemplateEntity(
                            id = targetId,
                            name = targetName,
                            content = tpl.content,
                            category = tpl.category,
                            createdAt = tpl.createdAt,
                            updatedAt = tpl.updatedAt,
                            pinned = tpl.pinned,
                            favorite = tpl.favorite
                        )
                    )
                    restoredTemplates++
                }

                for (wf in decoded.automations.workflows) {
                    val existing = automationDao.getWorkflowById(wf.id)
                    if (existing != null && conflictStrategy == RestoreConflictStrategy.SKIP_EXISTING) {
                        continue
                    }
                    val targetId = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        UUID.randomUUID().toString()
                    } else {
                        wf.id
                    }
                    val targetName = if (existing != null && conflictStrategy == RestoreConflictStrategy.KEEP_BOTH) {
                        "${wf.name} (Restored)"
                    } else {
                        wf.name
                    }
                    automationDao.upsertWorkflow(
                        WorkflowEntity(
                            id = targetId,
                            name = targetName,
                            description = wf.description,
                            serializedSteps = wf.serializedSteps,
                            createdAt = wf.createdAt,
                            updatedAt = wf.updatedAt,
                            pinned = wf.pinned
                        )
                    )
                    restoredWorkflows++
                }
            }

            // Transaction committed cleanly: clean up any replaced old attachment files
            staleLiveFilesToRemove.forEach { if (it.exists()) it.delete() }

            // 7. Restore encrypted Vault section if present & Vault is unlocked
            var restoredVaultItems = 0
            var vaultSkippedBecauseLocked = false
            val vaultEnvelope = decoded.vaultEnvelopeJson
            if (decoded.manifest.includesVault && vaultEnvelope != null) {
                if (vaultSessionManager.isUnlocked && vaultPassphrase != null) {
                    val vaultImport = vaultRepository.importEncryptedBackup(
                        passphrase = vaultPassphrase,
                        envelopeJson = vaultEnvelope,
                        conflictStrategy = conflictStrategy
                    )
                    restoredVaultItems = vaultImport.importedItems
                } else {
                    vaultSkippedBecauseLocked = true
                }
            }

            // 8. Optionally restore non-secret appearance/organization preferences
            var preferencesApplied = false
            val prefs = decoded.preferences
            if (applyPreferences && prefs != null) {
                preferencesRepository.setThemeMode(prefs.themeMode)
                preferencesRepository.setDefaultSortOrder(prefs.defaultSortOrder)
                preferencesRepository.setClipboardRetentionDays(prefs.clipboardRetentionDays)
                preferencesRepository.setCompactViewEnabled(prefs.compactViewEnabled)
                preferencesRepository.setShowPinnedSectionOnHome(prefs.showPinnedSectionOnHome)
                preferencesRepository.setShowRecentSectionOnHome(prefs.showRecentSectionOnHome)
                preferencesRepository.setSearchHistoryEnabled(prefs.searchHistoryEnabled)
                preferencesRepository.setAutoLockOnBackground(prefs.autoLockOnBackground)
                preferencesRepository.setInactivityLockTimeoutSeconds(prefs.inactivityLockTimeoutSeconds)
                preferencesRepository.setSecureScreenInVault(prefs.secureScreenInVault)
                preferencesApplied = true
            }

            onWorkspaceMutated()

            RestoreResult(
                restoredItems = restoredItems,
                skippedItems = skippedItems,
                restoredCollections = restoredCollections,
                restoredTags = restoredTags,
                restoredAttachments = restoredAttachments,
                restoredTemplates = restoredTemplates,
                restoredWorkflows = restoredWorkflows,
                restoredVaultItems = restoredVaultItems,
                vaultSkippedBecauseLocked = vaultSkippedBecauseLocked,
                preferencesApplied = preferencesApplied
            )
        } catch (t: Throwable) {
            // Roll back any newly copied attachment files if validation or transaction aborted.
            createdLiveFiles.forEach { if (it.exists()) it.delete() }
            throw t
        } finally {
            stagingDir.deleteRecursively()
            passphrase?.fill('\u0000')
            decodePassphrase?.fill('\u0000')
            vaultPassphrase?.fill('\u0000')
        }
    }

    private fun sortCollectionsTopologically(
        input: List<BackupCollectionRecord>
    ): List<BackupCollectionRecord> {
        val remaining = input.associateBy { it.id }.toMutableMap()
        val ordered = mutableListOf<BackupCollectionRecord>()
        val emittedIds = mutableSetOf<String>()
        var progressed = true
        while (remaining.isNotEmpty() && progressed) {
            progressed = false
            val iterator = remaining.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val parentId = entry.value.parentId
                if (parentId == null || parentId in emittedIds || !remaining.containsKey(parentId)) {
                    ordered += entry.value
                    emittedIds += entry.key
                    iterator.remove()
                    progressed = true
                }
            }
        }
        // Append any cyclic edge cleanly
        ordered.addAll(remaining.values)
        return ordered
    }
}

private fun CollectionEntity.toBackupRecord(): BackupCollectionRecord = BackupCollectionRecord(
    id = id,
    name = name,
    description = description,
    parentId = parentId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    sortOrder = sortOrder,
    colorHex = colorHex,
    iconName = iconName,
    pinned = pinned,
    favorite = favorite
)

private fun TagEntity.toBackupRecord(): BackupTagRecord = BackupTagRecord(
    id = id,
    name = name,
    colorHex = colorHex,
    createdAt = createdAt
)

private fun ContentItemEntity.toBackupRecord(): BackupContentItemRecord = BackupContentItemRecord(
    id = id,
    title = title,
    contentType = contentType,
    textContent = textContent,
    source = source,
    collectionId = collectionId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastAccessedAt = lastAccessedAt,
    pinned = pinned,
    favorite = favorite,
    archived = archived,
    expiresAt = expiresAt,
    deletedAt = deletedAt,
    contentFormat = contentFormat,
    languageLabel = languageLabel
)

private fun TemplateEntity.toBackupRecord(): BackupTemplateRecord = BackupTemplateRecord(
    id = id,
    name = name,
    content = content,
    category = category,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned,
    favorite = favorite
)

private fun WorkflowEntity.toBackupRecord(): BackupWorkflowRecord = BackupWorkflowRecord(
    id = id,
    name = name,
    description = wfDescriptionSafe(description),
    serializedSteps = serializedSteps,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned
)

private fun wfDescriptionSafe(value: String): String = value
