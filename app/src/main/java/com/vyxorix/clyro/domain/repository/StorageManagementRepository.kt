package com.vyxorix.clyro.domain.repository

/**
 * Snapshot of local disk and workspace record counts for Storage Management in Settings.
 */
data class WorkspaceStorageSummary(
    val activeItemsCount: Int = 0,
    val trashedItemsCount: Int = 0,
    val attachmentCount: Int = 0,
    val workspaceAttachmentBytes: Long = 0L,
    val vaultItemCount: Int = 0,
    val vaultBlobBytes: Long = 0L
)

/**
 * Repository for inspecting local storage usage and executing explicit user-confirmed cleanups
 * without ever destroying Private Vault data silently.
 */
interface StorageManagementRepository {
    suspend fun getStorageSummary(): WorkspaceStorageSummary
    suspend fun emptyWorkspaceTrash(): Int
    suspend fun deleteAllOrdinaryWorkspaceData()
}
