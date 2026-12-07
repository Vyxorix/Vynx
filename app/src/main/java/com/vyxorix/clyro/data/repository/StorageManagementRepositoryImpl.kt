package com.vyxorix.clyro.data.repository

import androidx.room.withTransaction
import com.vyxorix.clyro.core.common.DefaultDispatcherProvider
import com.vyxorix.clyro.core.common.DispatcherProvider
import com.vyxorix.clyro.core.database.ClyroDatabase
import com.vyxorix.clyro.domain.repository.StorageManagementRepository
import com.vyxorix.clyro.domain.repository.WorkspaceStorageSummary
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Computes real disk usage off the main thread and performs transactional workspace cleanup
 * while strictly leaving Private Vault tables and encrypted blobs untouched.
 */
class StorageManagementRepositoryImpl(
    private val database: ClyroDatabase,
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
