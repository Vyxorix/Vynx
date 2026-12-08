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
import com.vyxorix.vynx.data.local.TagSyncHelper
import com.vyxorix.vynx.data.local.toClipboardEntry
import com.vyxorix.vynx.data.local.toDomain
import com.vyxorix.vynx.domain.model.CaptureResult
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardEntry
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.repository.ClipboardRepository
import com.vyxorix.vynx.domain.usecase.SmartTitleGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Room-backed implementation of [ClipboardRepository] with duplicate detection,
 * atomic tag linking, retention enforcement, and recoverable Trash deletion.
 */
class ClipboardRepositoryImpl(
    private val database: VynxDatabase,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : ClipboardRepository {

    private val contentItemDao = database.contentItemDao()
    private val collectionDao = database.collectionDao()
    private val tagDao = database.tagDao()

    override fun observeEntries(
        filter: ClipboardFilter,
        query: String,
        sortOrder: SortOrder,
        collectionId: String?,
        tagId: String?
    ): Flow<List<ClipboardEntry>> {
        val trimmed = query.trim()
        val bucketMode = bucketModeFor(filter)
        val prioritizePinned = if (filter == ClipboardFilter.ACTIVE) 1 else 0
        val sortMode = sortModeFor(sortOrder)

        val daoFlow = if (trimmed.isEmpty()) {
            contentItemDao.observeFilteredClipboardWithDetails(
                bucketMode = bucketMode,
                collectionId = collectionId,
                tagId = tagId,
                prioritizePinned = prioritizePinned,
                sortMode = sortMode
            )
        } else {
            val escapedLike = escapeLike(trimmed)
            val ftsQuery = buildClipboardFtsQuery(trimmed)
            if (ftsQuery != null) {
                contentItemDao.observeFtsFilteredClipboardWithDetails(
                    bucketMode = bucketMode,
                    collectionId = collectionId,
                    tagId = tagId,
                    ftsQuery = ftsQuery,
                    escapedLike = escapedLike,
                    prioritizePinned = prioritizePinned,
                    sortMode = sortMode
                )
            } else {
                contentItemDao.observeSubstringFilteredClipboardWithDetails(
                    bucketMode = bucketMode,
                    collectionId = collectionId,
                    tagId = tagId,
                    escapedLike = escapedLike,
                    prioritizePinned = prioritizePinned,
                    sortMode = sortMode
                )
            }
        }

        return daoFlow
            .map { rows -> rows.map { it.toClipboardEntry() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()
    }

    override fun observeCollections(): Flow<List<WorkspaceCollection>> =
        collectionDao.observeAll()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override fun observeTags(): Flow<List<Tag>> =
        tagDao.observeAll()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override suspend fun getEntryById(id: String): ClipboardEntry? =
        contentItemDao.getWithDetailsById(id)?.toClipboardEntry()

    override suspend fun captureText(
        text: String,
        title: String?,
        source: CaptureSource,
        collectionId: String?,
        tagNames: List<String>,
        retentionDays: Int,
        allowDuplicate: Boolean
    ): CaptureResult {
        if (text.isBlank()) return CaptureResult.EmptyInput

        val now = timeProvider.nowMillis()
        val resolvedTitle = resolveTitle(title, text)

        return database.withTransaction {
            if (!allowDuplicate) {
                val existing = contentItemDao.findActiveDuplicateClipboard(text)
                if (existing != null) {
                    val refreshedExpiry = computeExpiresAt(now, retentionDays, existing.pinned)
                    contentItemDao.touchItem(
                        id = existing.id,
                        now = now,
                        expiresAt = refreshedExpiry
                    )
                    if (collectionId != null && existing.collectionId == null) {
                        contentItemDao.updateItemContent(
                            id = existing.id,
                            title = existing.title,
                            textContent = existing.textContent,
                            collectionId = collectionId,
                            now = now
                        )
                    }
                    if (tagNames.isNotEmpty()) {
                        attachTags(itemId = existing.id, tagNames = tagNames, now = now, replaceExisting = false)
                    }
                    return@withTransaction CaptureResult.DuplicateUpdated(existing.id)
                }
            }

            val id = UUID.randomUUID().toString()
            val expiresAt = computeExpiresAt(now, retentionDays, pinned = false)
            contentItemDao.insert(
                ContentItemEntity(
                    id = id,
                    title = resolvedTitle,
                    contentType = ContentType.CLIPBOARD,
                    textContent = text,
                    source = source.storageValue,
                    collectionId = collectionId,
                    createdAt = now,
                    updatedAt = now,
                    lastAccessedAt = now,
                    pinned = false,
                    favorite = false,
                    archived = false,
                    expiresAt = expiresAt,
                    deletedAt = null,
                    protectionScope = ProtectionScope.STANDARD
                )
            )
            if (tagNames.isNotEmpty()) {
                attachTags(itemId = id, tagNames = tagNames, now = now, replaceExisting = true)
            }
            CaptureResult.Created(id)
        }
    }

    override suspend fun updateEntry(
        id: String,
        title: String,
        textContent: String,
        collectionId: String?,
        tagNames: List<String>
    ): Boolean {
        if (textContent.isBlank()) return false
        val now = timeProvider.nowMillis()
        val resolvedTitle = resolveTitle(title, textContent)

        return database.withTransaction {
            val updatedRows = contentItemDao.updateItemContent(
                id = id,
                title = resolvedTitle,
                textContent = textContent,
                collectionId = collectionId,
                now = now
            )
            if (updatedRows == 0) return@withTransaction false
            attachTags(itemId = id, tagNames = tagNames, now = now, replaceExisting = true)
            true
        }
    }

    override suspend fun setPinned(id: String, pinned: Boolean, retentionDays: Int) {
        val now = timeProvider.nowMillis()
        val item = contentItemDao.getById(id) ?: return
        val newExpiresAt = if (pinned) {
            null
        } else {
            computeExpiresAt(item.createdAt, retentionDays, pinned = false)
        }
        contentItemDao.updatePinned(id = id, pinned = pinned, expiresAt = newExpiresAt, now = now)
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        contentItemDao.updateFavorite(id = id, favorite = favorite, now = timeProvider.nowMillis())
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        contentItemDao.updateArchived(id = id, archived = archived, now = timeProvider.nowMillis())
    }

    override suspend fun moveToTrash(id: String) {
        val now = timeProvider.nowMillis()
        contentItemDao.updateDeletedAt(id = id, deletedAt = now, now = now)
    }

    override suspend fun restoreFromTrash(id: String) {
        contentItemDao.updateDeletedAt(id = id, deletedAt = null, now = timeProvider.nowMillis())
    }

    override suspend fun deletePermanently(id: String) {
        contentItemDao.deleteById(id)
    }

    override suspend fun emptyTrash(): Int = contentItemDao.emptyClipboardTrash()

    override suspend fun markAccessed(id: String) {
        contentItemDao.updateLastAccessed(id = id, now = timeProvider.nowMillis())
    }

    override suspend fun createCollection(name: String, description: String): WorkspaceCollection {
        val cleanName = name.trim().ifBlank { "Untitled Collection" }
        val now = timeProvider.nowMillis()
        val entity = CollectionEntity(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            description = description.trim(),
            parentId = null,
            createdAt = now,
            updatedAt = now,
            sortOrder = 0,
            colorHex = null,
            iconName = null,
            pinned = false,
            favorite = false
        )
        collectionDao.upsert(entity)
        return entity.toDomain()
    }

    override suspend fun applyRetentionPolicy(retentionDays: Int): Int {
        val now = timeProvider.nowMillis()
        return database.withTransaction {
            contentItemDao.recalculateClipboardExpirations(retentionDays)
            contentItemDao.expireUnpinnedItems(now)
        }
    }

    override suspend fun searchActiveEntries(query: String): List<ClipboardEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val escapedLike = escapeLike(trimmed)
        val ftsQuery = buildClipboardFtsQuery(trimmed)
        val results = if (ftsQuery != null) {
            contentItemDao.searchActiveClipboardFtsWithDetails(
                ftsQuery = ftsQuery,
                escapedLike = escapedLike
            )
        } else {
            contentItemDao.searchActiveClipboardWithDetails(escapedLike)
        }
        return results.map { it.toClipboardEntry() }
    }

    private fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    private fun buildClipboardFtsQuery(trimmed: String): String? {
        val sanitized = trimmed.replace("\"", "").trim()
        if (sanitized.isEmpty()) return null
        val hasWordChars = sanitized.any { it.isLetterOrDigit() || it == '_' }
        if (!hasWordChars) return null
        val isSingleWord = sanitized.none { !it.isLetterOrDigit() && it != '_' }
        return if (isSingleWord) "\"$sanitized\"*" else "\"$sanitized\""
    }

    private fun bucketModeFor(filter: ClipboardFilter): Int = when (filter) {
        ClipboardFilter.ACTIVE -> 0
        ClipboardFilter.PINNED -> 1
        ClipboardFilter.FAVORITES -> 2
        ClipboardFilter.ARCHIVED -> 3
        ClipboardFilter.TRASH -> 4
    }

    private fun sortModeFor(sortOrder: SortOrder): Int = when (sortOrder) {
        SortOrder.UPDATED_DESC -> 0
        SortOrder.CREATED_DESC -> 1
        SortOrder.TITLE_ASC -> 2
    }

    private suspend fun attachTags(
        itemId: String,
        tagNames: List<String>,
        now: Long,
        replaceExisting: Boolean
    ) {
        TagSyncHelper.attachTags(
            tagDao = tagDao,
            itemId = itemId,
            tagNames = tagNames,
            now = now,
            replaceExisting = replaceExisting
        )
    }

    private fun resolveTitle(explicitTitle: String?, text: String): String =
        SmartTitleGenerator.generate(
            explicitTitle = explicitTitle,
            content = text,
            contentType = ContentType.CLIPBOARD
        )

    private fun computeExpiresAt(baseMillis: Long, retentionDays: Int, pinned: Boolean): Long? {
        if (pinned || retentionDays <= 0) return null
        return baseMillis + retentionDays.toLong() * MILLIS_PER_DAY
    }

    companion object {
        private const val MILLIS_PER_DAY: Long = 86_400_000L
    }
}
