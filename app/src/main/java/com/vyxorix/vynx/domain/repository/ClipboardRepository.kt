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

import com.vyxorix.vynx.domain.model.CaptureResult
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardEntry
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing clipboard entries, duplicates, retention, tags, and collections.
 */
interface ClipboardRepository {
    fun observeEntries(
        filter: ClipboardFilter,
        query: String = "",
        sortOrder: SortOrder = SortOrder.UPDATED_DESC,
        collectionId: String? = null,
        tagId: String? = null
    ): Flow<List<ClipboardEntry>>

    fun observeCollections(): Flow<List<WorkspaceCollection>>

    fun observeTags(): Flow<List<Tag>>

    suspend fun getEntryById(id: String): ClipboardEntry?

    suspend fun captureText(
        text: String,
        title: String? = null,
        source: CaptureSource = CaptureSource.MANUAL,
        collectionId: String? = null,
        tagNames: List<String> = emptyList(),
        retentionDays: Int = UserPreferences.DEFAULT_CLIPBOARD_RETENTION_DAYS,
        allowDuplicate: Boolean = false
    ): CaptureResult

    suspend fun updateEntry(
        id: String,
        title: String,
        textContent: String,
        collectionId: String?,
        tagNames: List<String>
    ): Boolean

    suspend fun setPinned(id: String, pinned: Boolean, retentionDays: Int)

    suspend fun setFavorite(id: String, favorite: Boolean)

    suspend fun setArchived(id: String, archived: Boolean)

    suspend fun moveToTrash(id: String)

    suspend fun restoreFromTrash(id: String)

    suspend fun deletePermanently(id: String)

    suspend fun emptyTrash(): Int

    suspend fun markAccessed(id: String)

    suspend fun createCollection(name: String, description: String = ""): WorkspaceCollection

    suspend fun applyRetentionPolicy(retentionDays: Int): Int

    suspend fun searchActiveEntries(query: String): List<ClipboardEntry>
}
