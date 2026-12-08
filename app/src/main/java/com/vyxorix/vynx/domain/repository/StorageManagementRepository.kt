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
