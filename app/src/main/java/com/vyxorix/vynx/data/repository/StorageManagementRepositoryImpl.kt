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
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.domain.repository.StorageManagementRepository
import com.vyxorix.vynx.domain.repository.WorkspaceStorageSummary
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Computes real disk usage off the main thread and performs transactional workspace cleanup
 * while strictly leaving Private Vault tables and encrypted blobs untouched.
 */
class StorageManagementRepositoryImpl(
    private val database: VynxDatabase,
    private val workspaceAttachmentsDir: File,
    private val vaultBlobsDir: File,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    private val onWorkspaceMutated: () -> Unit = {}
) : StorageManagementRepository {

    private val contentItemDao = database.contentItemDao()
    private val attachmentDao = database.attachmentDao()
    private val collectionDao = database.collectionDao()
    private val tagDao = database.tagDao()
    private val automationDao = database.automationDao()
    private val searchDao = database.searchDao()
    private val vaultDao = database.vaultDao()

    override suspend fun getStorageSummary(): WorkspaceStorageSummary = withContext(dispatchers.io) {
        val activeCount = contentItemDao.getActiveStandardCountSnapshot()
        val trashedCount = contentItemDao.getTrashedStandardSnapshot().size
        val attachments = attachmentDao.getAllSnapshot()
        val workspaceBytes = directorySizeBytes(workspaceAttachmentsDir)
        val vaultCount = vaultDao.getAllEncryptedSnapshot().size
        val vaultBytes = directorySizeBytes(vaultBlobsDir)

        WorkspaceStorageSummary(
            activeItemsCount = activeCount,
            trashedItemsCount = trashedCount,
            attachmentCount = attachments.size,
            workspaceAttachmentBytes = workspaceBytes,
            vaultItemCount = vaultCount,
            vaultBlobBytes = vaultBytes
        )
    }

    override suspend fun emptyWorkspaceTrash(): Int = withContext(dispatchers.io) {
        val trashedIds = contentItemDao.getTrashedStandardSnapshot().map { it.id }
        if (trashedIds.isEmpty()) return@withContext 0

        val filesToDelete = mutableListOf<File>()
        for (itemId in trashedIds) {
            attachmentDao.getForItem(itemId).forEach { att ->
                filesToDelete += File(workspaceAttachmentsDir, att.blobFileName)
            }
        }

        val removed = database.withTransaction {
            contentItemDao.emptyAllStandardTrash()
        }
        filesToDelete.forEach { if (it.exists()) it.delete() }
        onWorkspaceMutated()
        removed
    }

    override suspend fun deleteAllOrdinaryWorkspaceData(): Unit = withContext(dispatchers.io) {
        database.withTransaction {
            contentItemDao.deleteAllStandardItems()
            collectionDao.deleteAll()
            tagDao.deleteAll()
            automationDao.deleteAllTemplates()
            automationDao.deleteAllWorkflows()
            searchDao.clearSearchHistory()
        }
        if (workspaceAttachmentsDir.exists()) {
            workspaceAttachmentsDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        onWorkspaceMutated()
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                total += file.length()
            }
        }
        return total
    }
}
