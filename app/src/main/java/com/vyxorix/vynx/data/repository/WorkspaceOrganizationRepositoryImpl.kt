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
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import com.vyxorix.vynx.data.local.TagSyncHelper
import com.vyxorix.vynx.data.local.toDomain
import com.vyxorix.vynx.data.local.toWorkspaceEntry
import com.vyxorix.vynx.domain.model.CollectionDeleteStrategy
import com.vyxorix.vynx.domain.model.CollectionSummary
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.OrganizationFilter
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.TagSummary
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import com.vyxorix.vynx.domain.usecase.SmartTitleGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Room-backed implementation for Notes, Snippets, nested Collections, Tags, and bulk organization.
 */
class WorkspaceOrganizationRepositoryImpl(
    private val database: VynxDatabase,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : WorkspaceOrganizationRepository {

    private val contentItemDao = database.contentItemDao()
    private val collectionDao = database.collectionDao()
    private val tagDao = database.tagDao()

    override fun observeEntries(
        collectionId: String?,
        filter: OrganizationFilter,
        sortOrder: SortOrder,
        tagId: String?,
        query: String
    ): Flow<List<WorkspaceEntry>> {
        val normalizedQuery = query.trim().lowercase()
        return contentItemDao.observeAllWorkspaceWithDetails()
            .map { rows ->
                rows.asSequence()
                    .map { it.toWorkspaceEntry() }
                    .filter { entry ->
                        if (collectionId != null) {
                            entry.item.collectionId == collectionId &&
                                entry.item.deletedAt == null &&
                                !entry.item.archived
                        } else {
                            matchesOrganizationFilter(entry, filter)
                        }
                    }
                    .filter { entry -> tagId == null || entry.tags.any { it.id == tagId } }
                    .filter { entry -> matchesQuery(entry, normalizedQuery) }
                    .sortedWith(entryComparator(sortOrder))
                    .toList()
            }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()
    }

    override fun observeCollectionSummaries(): Flow<List<CollectionSummary>> =
        combine(
            collectionDao.observeAll(),
            contentItemDao.observeAllWorkspaceWithDetails()
        ) { collections, items ->
            val itemCounts = HashMap<String, Int>(collections.size)
            for (entry in items) {
                val item = entry.item
                if (item.deletedAt == null && !item.archived) {
                    val colId = item.collectionId ?: continue
                    itemCounts[colId] = (itemCounts[colId] ?: 0) + 1
                }
            }
            val childCounts = HashMap<String, Int>(collections.size)
            for (col in collections) {
                val parentId = col.parentId ?: continue
                childCounts[parentId] = (childCounts[parentId] ?: 0) + 1
            }
            collections.map { col ->
                CollectionSummary(
                    collection = col.toDomain(),
                    activeItemCount = itemCounts[col.id] ?: 0,
                    childCollectionCount = childCounts[col.id] ?: 0
                )
            }
        }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override fun observeTagSummaries(): Flow<List<TagSummary>> =
        combine(
            tagDao.observeAll(),
            contentItemDao.observeAllWorkspaceWithDetails()
        ) { tags, items ->
            val tagCounts = HashMap<String, Int>(tags.size)
            for (entry in items) {
                if (entry.item.deletedAt == null && !entry.item.archived) {
                    for (tag in entry.tags) {
                        tagCounts[tag.id] = (tagCounts[tag.id] ?: 0) + 1
                    }
                }
            }
            tags.map { tag ->
                TagSummary(
                    tag = tag.toDomain(),
                    itemCount = tagCounts[tag.id] ?: 0
                )
            }
        }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override suspend fun getEntryById(id: String): WorkspaceEntry? =
        contentItemDao.getWithDetailsById(id)?.toWorkspaceEntry()

    override suspend fun saveNoteOrSnippet(
        id: String?,
        title: String,
        content: String,
        contentType: ContentType,
        contentFormat: NoteFormat,
        languageLabel: String?,
        collectionId: String?,
        tagNames: List<String>
    ): String {
        val now = timeProvider.nowMillis()
        val resolvedTitle = SmartTitleGenerator.generate(
            explicitTitle = title,
            content = content,
            contentType = contentType,
            languageLabel = languageLabel
        )
        val cleanLanguage = if (contentType == ContentType.CODE_SNIPPET || contentFormat == NoteFormat.CODE) {
            languageLabel?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        return database.withTransaction {
            val targetId = id ?: UUID.randomUUID().toString()
            val existing = if (id != null) contentItemDao.getById(id) else null

            if (existing == null) {
                contentItemDao.insert(
                    ContentItemEntity(
                        id = targetId,
                        title = resolvedTitle,
                        contentType = contentType,
                        textContent = content,
                        source = "workspace",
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
                        contentFormat = contentFormat,
                        languageLabel = cleanLanguage
                    )
                )
            } else {
                contentItemDao.updateNoteItem(
                    id = targetId,
                    title = resolvedTitle,
                    contentType = contentType,
                    textContent = content,
                    contentFormat = contentFormat,
                    languageLabel = cleanLanguage,
                    collectionId = collectionId,
                    now = now
                )
            }

            TagSyncHelper.attachTags(
                tagDao = tagDao,
                itemId = targetId,
                tagNames = tagNames,
                now = now,
                replaceExisting = true
            )
            targetId
        }
    }

    override suspend fun saveCollection(
        id: String?,
        name: String,
        description: String,
        parentId: String?,
        colorHex: Long?,
        iconName: String?,
        pinned: Boolean,
        favorite: Boolean
    ): WorkspaceCollection {
        val now = timeProvider.nowMillis()
        val cleanName = name.trim().ifBlank { "Untitled Folder" }

        return database.withTransaction {
            val existing = if (id != null) collectionDao.getById(id) else null
            val targetId = existing?.id ?: (id ?: UUID.randomUUID().toString())
            val safeParentId = sanitizeParentId(
                collectionId = targetId,
                requestedParentId = parentId,
                allCollections = collectionDao.getAllSnapshot()
            )
            val sortOrder = existing?.sortOrder ?: (collectionDao.getMaxSortOrder() + 1)

            val entity = CollectionEntity(
                id = targetId,
                name = cleanName,
                description = description.trim(),
                parentId = safeParentId,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                sortOrder = sortOrder,
                colorHex = colorHex,
                iconName = iconName,
                pinned = pinned,
                favorite = favorite
            )
            collectionDao.upsert(entity)
            entity.toDomain()
        }
    }

    override suspend fun reorderCollection(id: String, moveUp: Boolean) {
        val now = timeProvider.nowMillis()
        database.withTransaction {
            val target = collectionDao.getById(id) ?: return@withTransaction
            val siblings = collectionDao.getAllSnapshot()
                .filter { it.parentId == target.parentId }
                .sortedWith(compareBy<CollectionEntity> { it.sortOrder }.thenBy { it.name.lowercase() })
            val index = siblings.indexOfFirst { it.id == id }
            if (index == -1) return@withTransaction
            val swapIndex = if (moveUp) index - 1 else index + 1
            if (swapIndex !in siblings.indices) return@withTransaction

            val mutable = siblings.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(swapIndex, item)
            mutable.forEachIndexed { idx, col ->
                collectionDao.updateSortOrder(col.id, idx, now)
            }
        }
    }

    override suspend fun toggleCollectionPinned(id: String, pinned: Boolean) {
        collectionDao.updatePinned(id, pinned, timeProvider.nowMillis())
    }

    override suspend fun toggleCollectionFavorite(id: String, favorite: Boolean) {
        collectionDao.updateFavorite(id, favorite, timeProvider.nowMillis())
    }

    override suspend fun deleteCollectionSafely(
        collectionId: String,
        strategy: CollectionDeleteStrategy
    ) {
        val now = timeProvider.nowMillis()
        database.withTransaction {
            val target = collectionDao.getById(collectionId) ?: return@withTransaction
            // Promote nested child collections to the deleted folder's parent so hierarchy isn't lost.
            collectionDao.reparentChildren(
                oldParentId = collectionId,
                newParentId = target.parentId,
                now = now
            )

            when (strategy) {
                CollectionDeleteStrategy.MoveItemsToUnassigned -> {
                    contentItemDao.reassignCollectionItems(
                        sourceCollectionId = collectionId,
                        targetCollectionId = null,
                        now = now
                    )
                }
                is CollectionDeleteStrategy.MoveItemsToCollection -> {
                    val destination = strategy.targetCollectionId.takeIf { it != collectionId }
                    contentItemDao.reassignCollectionItems(
                        sourceCollectionId = collectionId,
                        targetCollectionId = destination,
                        now = now
                    )
                }
                CollectionDeleteStrategy.MoveItemsToTrash -> {
                    contentItemDao.trashCollectionItems(
                        sourceCollectionId = collectionId,
                        now = now
                    )
                }
            }

            collectionDao.deleteById(collectionId)
        }
    }

    override suspend fun moveItemsToCollection(itemIds: List<String>, targetCollectionId: String?) {
        if (itemIds.isEmpty()) return
        contentItemDao.moveItemsToCollection(itemIds, targetCollectionId, timeProvider.nowMillis())
    }

    override suspend fun addTagsToItems(itemIds: List<String>, tagNames: List<String>) {
        if (itemIds.isEmpty() || tagNames.isEmpty()) return
        val now = timeProvider.nowMillis()
        database.withTransaction {
            itemIds.forEach { itemId ->
                TagSyncHelper.attachTags(
                    tagDao = tagDao,
                    itemId = itemId,
                    tagNames = tagNames,
                    now = now,
                    replaceExisting = false
                )
            }
        }
    }

    override suspend fun bulkSetArchived(itemIds: List<String>, archived: Boolean) {
        if (itemIds.isEmpty()) return
        contentItemDao.bulkUpdateArchived(itemIds, archived, timeProvider.nowMillis())
    }

    override suspend fun bulkMoveToTrash(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        contentItemDao.bulkUpdateDeletedAt(itemIds, timeProvider.nowMillis(), timeProvider.nowMillis())
    }

    override suspend fun togglePinned(id: String, pinned: Boolean) {
        val now = timeProvider.nowMillis()
        val item = contentItemDao.getById(id) ?: return
        val expiresAt = if (pinned) null else item.expiresAt
        contentItemDao.updatePinned(id = id, pinned = pinned, expiresAt = expiresAt, now = now)
    }

    override suspend fun toggleFavorite(id: String, favorite: Boolean) {
        contentItemDao.updateFavorite(id = id, favorite = favorite, now = timeProvider.nowMillis())
    }

    override suspend fun restoreFromTrash(id: String) {
        contentItemDao.updateDeletedAt(id = id, deletedAt = null, now = timeProvider.nowMillis())
    }

    override suspend fun deletePermanently(id: String) {
        contentItemDao.deleteById(id)
    }

    override suspend fun createTag(name: String, colorHex: Long?): Tag {
        val cleanName = name.trim().ifBlank { "tag" }
        val existing = tagDao.findByNameIgnoreCase(cleanName)
        if (existing != null) return existing.toDomain()

        val now = timeProvider.nowMillis()
        val entity = TagEntity(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            colorHex = colorHex,
            createdAt = now
        )
        tagDao.insertIgnore(entity)
        return (tagDao.findByNameIgnoreCase(cleanName) ?: entity).toDomain()
    }

    override suspend fun renameTag(id: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val conflict = tagDao.findByNameIgnoreCase(clean)
        if (conflict != null && conflict.id != id) return false
        tagDao.renameTag(id, clean)
        return true
    }

    override suspend fun deleteTag(id: String) {
        tagDao.deleteById(id)
    }

    private fun sanitizeParentId(
        collectionId: String,
        requestedParentId: String?,
        allCollections: List<CollectionEntity>
    ): String? {
        if (requestedParentId == null || requestedParentId == collectionId) return null
        val parentMap = allCollections.associate { it.id to it.parentId }
        var cursor: String? = requestedParentId
        val visited = mutableSetOf<String>()
        while (cursor != null) {
            if (cursor == collectionId || !visited.add(cursor)) {
                return null
            }
            cursor = parentMap[cursor]
        }
        return requestedParentId
    }

    private fun matchesOrganizationFilter(
        entry: WorkspaceEntry,
        filter: OrganizationFilter
    ): Boolean {
        val item = entry.item
        return when (filter) {
            OrganizationFilter.ALL -> item.deletedAt == null && !item.archived
            OrganizationFilter.NOTES -> item.deletedAt == null && !item.archived &&
                (item.contentType == ContentType.NOTE || item.contentType == ContentType.MARKDOWN || item.contentType == ContentType.TEXT)
            OrganizationFilter.SNIPPETS -> item.deletedAt == null && !item.archived &&
                item.contentType == ContentType.CODE_SNIPPET
            OrganizationFilter.CLIPBOARD -> item.deletedAt == null && !item.archived &&
                item.contentType == ContentType.CLIPBOARD
            OrganizationFilter.UNASSIGNED -> item.deletedAt == null && !item.archived &&
                item.collectionId == null
            OrganizationFilter.PINNED -> item.deletedAt == null && !item.archived && item.pinned
            OrganizationFilter.FAVORITES -> item.deletedAt == null && !item.archived && item.favorite
            OrganizationFilter.ARCHIVED -> item.deletedAt == null && item.archived
            OrganizationFilter.TRASH -> item.deletedAt != null
        }
    }

    private fun matchesQuery(entry: WorkspaceEntry, normalizedQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return entry.item.title.lowercase().contains(normalizedQuery) ||
            entry.item.textContent.lowercase().contains(normalizedQuery) ||
            (entry.item.languageLabel?.lowercase()?.contains(normalizedQuery) == true) ||
            entry.tags.any { it.name.lowercase().contains(normalizedQuery) } ||
            (entry.collection?.name?.lowercase()?.contains(normalizedQuery) == true)
    }

    private fun entryComparator(sortOrder: SortOrder): Comparator<WorkspaceEntry> = Comparator { a, b ->
        if (a.item.pinned != b.item.pinned) {
            return@Comparator if (a.item.pinned) -1 else 1
        }
        when (sortOrder) {
            SortOrder.UPDATED_DESC -> b.item.updatedAt.compareTo(a.item.updatedAt)
            SortOrder.CREATED_DESC -> b.item.createdAt.compareTo(a.item.createdAt)
            SortOrder.TITLE_ASC -> a.item.title.lowercase().compareTo(b.item.title.lowercase())
        }
    }
}
