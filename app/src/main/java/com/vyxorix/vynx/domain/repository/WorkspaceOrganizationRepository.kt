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

import com.vyxorix.vynx.domain.model.CollectionDeleteStrategy
import com.vyxorix.vynx.domain.model.CollectionSummary
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.OrganizationFilter
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.TagSummary
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import kotlinx.coroutines.flow.Flow

/**
 * Contract for Notes, Code Snippets, nested Collections, Tags, and bulk organization.
 */
interface WorkspaceOrganizationRepository {

    fun observeEntries(
        collectionId: String? = null,
        filter: OrganizationFilter = OrganizationFilter.ALL,
        sortOrder: SortOrder = SortOrder.UPDATED_DESC,
        tagId: String? = null,
        query: String = ""
    ): Flow<List<WorkspaceEntry>>

    fun observeCollectionSummaries(): Flow<List<CollectionSummary>>

    fun observeTagSummaries(): Flow<List<TagSummary>>

    suspend fun getEntryById(id: String): WorkspaceEntry?

    suspend fun saveNoteOrSnippet(
        id: String?,
        title: String,
        content: String,
        contentType: ContentType,
        contentFormat: NoteFormat,
        languageLabel: String?,
        collectionId: String?,
        tagNames: List<String>
    ): String

    suspend fun saveCollection(
        id: String?,
        name: String,
        description: String,
        parentId: String?,
        colorHex: Long?,
        iconName: String?,
        pinned: Boolean,
        favorite: Boolean
    ): WorkspaceCollection

    suspend fun reorderCollection(id: String, moveUp: Boolean)

    suspend fun toggleCollectionPinned(id: String, pinned: Boolean)

    suspend fun toggleCollectionFavorite(id: String, favorite: Boolean)

    suspend fun deleteCollectionSafely(
        collectionId: String,
        strategy: CollectionDeleteStrategy
    )

    suspend fun moveItemsToCollection(itemIds: List<String>, targetCollectionId: String?)

    suspend fun addTagsToItems(itemIds: List<String>, tagNames: List<String>)

    suspend fun bulkSetArchived(itemIds: List<String>, archived: Boolean)

    suspend fun bulkMoveToTrash(itemIds: List<String>)

    suspend fun togglePinned(id: String, pinned: Boolean)

    suspend fun toggleFavorite(id: String, favorite: Boolean)

    suspend fun restoreFromTrash(id: String)

    suspend fun deletePermanently(id: String)

    suspend fun createTag(name: String, colorHex: Long? = null): Tag

    suspend fun renameTag(id: String, newName: String): Boolean

    suspend fun deleteTag(id: String)
}
