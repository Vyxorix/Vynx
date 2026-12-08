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

package com.vyxorix.vynx.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.model.ContentItemWithDetails
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for ordinary workspace items.
 * All workspace queries exclude VAULT-scoped records.
 */
@Dao
interface ContentItemDao {

    @Query(
        """
        SELECT COUNT(*) FROM content_items
        WHERE protection_scope = 'STANDARD' AND deleted_at IS NULL AND archived = 0
        """
    )
    fun observeActiveCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM content_items
        WHERE protection_scope = 'STANDARD'
          AND deleted_at IS NULL
          AND archived = 0
          AND pinned = 1
        ORDER BY updated_at DESC
        LIMIT :limit
        """
    )
    fun observePinnedItems(limit: Int): Flow<List<ContentItemEntity>>

    @Query(
        """
        SELECT * FROM content_items
        WHERE protection_scope = 'STANDARD'
          AND deleted_at IS NULL
          AND archived = 0
        ORDER BY last_accessed_at DESC, updated_at DESC
        LIMIT :limit
        """
    )
    fun observeRecentItems(limit: Int): Flow<List<ContentItemEntity>>

    @Transaction
    @Query(
        """
        SELECT * FROM content_items
        WHERE protection_scope = 'STANDARD'
        ORDER BY updated_at DESC
        """
    )
    fun observeAllWorkspaceWithDetails(): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM content_items ci
        WHERE ci.content_type = 'CLIPBOARD'
          AND ci.protection_scope = 'STANDARD'
          AND (
              (:bucketMode = 0 AND ci.deleted_at IS NULL AND ci.archived = 0)
              OR (:bucketMode = 1 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.pinned = 1)
              OR (:bucketMode = 2 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.favorite = 1)
              OR (:bucketMode = 3 AND ci.deleted_at IS NULL AND ci.archived = 1)
              OR (:bucketMode = 4 AND ci.deleted_at IS NOT NULL)
          )
          AND (:collectionId IS NULL OR ci.collection_id = :collectionId)
          AND (
              :tagId IS NULL
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
        ORDER BY
          CASE WHEN :prioritizePinned = 1 THEN ci.pinned ELSE 0 END DESC,
          CASE WHEN :sortMode = 0 THEN ci.updated_at END DESC,
          CASE WHEN :sortMode = 1 THEN ci.created_at END DESC,
          CASE WHEN :sortMode = 2 THEN LOWER(ci.title) END ASC,
          ci.updated_at DESC
        """
    )
    fun observeFilteredClipboardWithDetails(
        bucketMode: Int,
        collectionId: String?,
        tagId: String?,
        prioritizePinned: Int,
        sortMode: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM content_items ci
        WHERE ci.content_type = 'CLIPBOARD'
          AND ci.protection_scope = 'STANDARD'
          AND (
              (:bucketMode = 0 AND ci.deleted_at IS NULL AND ci.archived = 0)
              OR (:bucketMode = 1 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.pinned = 1)
              OR (:bucketMode = 2 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.favorite = 1)
              OR (:bucketMode = 3 AND ci.deleted_at IS NULL AND ci.archived = 1)
              OR (:bucketMode = 4 AND ci.deleted_at IS NOT NULL)
          )
          AND (:collectionId IS NULL OR ci.collection_id = :collectionId)
          AND (
              :tagId IS NULL
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
          AND (
              ci.rowid IN (
                  SELECT docid FROM content_items_fts
                  WHERE content_items_fts MATCH :ftsQuery
              )
              OR ci.title LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx2
                  JOIN tags t2 ON tx2.tag_id = t2.id
                  WHERE tx2.item_id = ci.id AND t2.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
              OR EXISTS (
                  SELECT 1 FROM collections c2
                  WHERE c2.id = ci.collection_id AND c2.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
          )
        ORDER BY
          CASE WHEN :prioritizePinned = 1 THEN ci.pinned ELSE 0 END DESC,
          CASE WHEN :sortMode = 0 THEN ci.updated_at END DESC,
          CASE WHEN :sortMode = 1 THEN ci.created_at END DESC,
          CASE WHEN :sortMode = 2 THEN LOWER(ci.title) END ASC,
          ci.updated_at DESC
        """
    )
    fun observeFtsFilteredClipboardWithDetails(
        bucketMode: Int,
        collectionId: String?,
        tagId: String?,
        ftsQuery: String,
        escapedLike: String,
        prioritizePinned: Int,
        sortMode: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM content_items ci
        WHERE ci.content_type = 'CLIPBOARD'
          AND ci.protection_scope = 'STANDARD'
          AND (
              (:bucketMode = 0 AND ci.deleted_at IS NULL AND ci.archived = 0)
              OR (:bucketMode = 1 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.pinned = 1)
              OR (:bucketMode = 2 AND ci.deleted_at IS NULL AND ci.archived = 0 AND ci.favorite = 1)
              OR (:bucketMode = 3 AND ci.deleted_at IS NULL AND ci.archived = 1)
              OR (:bucketMode = 4 AND ci.deleted_at IS NOT NULL)
          )
          AND (:collectionId IS NULL OR ci.collection_id = :collectionId)
          AND (
              :tagId IS NULL
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
          AND (
              ci.title LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx2
                  JOIN tags t2 ON tx2.tag_id = t2.id
                  WHERE tx2.item_id = ci.id AND t2.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
              OR EXISTS (
                  SELECT 1 FROM collections c2
                  WHERE c2.id = ci.collection_id AND c2.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
          )
        ORDER BY
          CASE WHEN :prioritizePinned = 1 THEN ci.pinned ELSE 0 END DESC,
          CASE WHEN :sortMode = 0 THEN ci.updated_at END DESC,
          CASE WHEN :sortMode = 1 THEN ci.created_at END DESC,
          CASE WHEN :sortMode = 2 THEN LOWER(ci.title) END ASC,
          ci.updated_at DESC
        """
    )
    fun observeSubstringFilteredClipboardWithDetails(
        bucketMode: Int,
        collectionId: String?,
        tagId: String?,
        escapedLike: String,
        prioritizePinned: Int,
        sortMode: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM content_items
        WHERE id = :id AND protection_scope = 'STANDARD'
        LIMIT 1
        """
    )
    suspend fun getWithDetailsById(id: String): ContentItemWithDetails?

    @Query("SELECT * FROM content_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ContentItemEntity?

    @Query(
        """
        SELECT * FROM content_items
        WHERE content_type = 'CLIPBOARD'
          AND protection_scope = 'STANDARD'
          AND deleted_at IS NULL
          AND archived = 0
          AND text_content = :textContent
        ORDER BY updated_at DESC
        LIMIT 1
        """
    )
    suspend fun findActiveDuplicateClipboard(textContent: String): ContentItemEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: ContentItemEntity)

    @Upsert
    suspend fun upsert(item: ContentItemEntity)

    @Query(
        """
        UPDATE content_items
        SET updated_at = :now, last_accessed_at = :now, expires_at = :expiresAt
        WHERE id = :id
        """
    )
    suspend fun touchItem(id: String, now: Long, expiresAt: Long?)

    @Query(
        """
        UPDATE content_items
        SET title = :title, text_content = :textContent, collection_id = :collectionId, updated_at = :now
        WHERE id = :id
        """
    )
    suspend fun updateItemContent(
        id: String,
        title: String,
        textContent: String,
        collectionId: String?,
        now: Long
    ): Int

    @Query(
        """
        UPDATE content_items
        SET title = :title,
            content_type = :contentType,
            text_content = :textContent,
            content_format = :contentFormat,
            language_label = :languageLabel,
            collection_id = :collectionId,
            updated_at = :now,
            last_accessed_at = :now
        WHERE id = :id
        """
    )
    suspend fun updateNoteItem(
        id: String,
        title: String,
        contentType: ContentType,
        textContent: String,
        contentFormat: NoteFormat,
        languageLabel: String?,
        collectionId: String?,
        now: Long
    ): Int

    @Query(
        """
        UPDATE content_items
        SET collection_id = :targetCollectionId, updated_at = :now
        WHERE id IN (:itemIds) AND protection_scope = 'STANDARD'
        """
    )
    suspend fun moveItemsToCollection(itemIds: List<String>, targetCollectionId: String?, now: Long)

    @Query(
        """
        UPDATE content_items
        SET archived = :archived, updated_at = :now
        WHERE id IN (:itemIds) AND protection_scope = 'STANDARD'
        """
    )
    suspend fun bulkUpdateArchived(itemIds: List<String>, archived: Boolean, now: Long)

    @Query(
        """
        UPDATE content_items
        SET deleted_at = :deletedAt, updated_at = :now
        WHERE id IN (:itemIds) AND protection_scope = 'STANDARD'
        """
    )
    suspend fun bulkUpdateDeletedAt(itemIds: List<String>, deletedAt: Long?, now: Long)

    @Query(
        """
        UPDATE content_items
        SET collection_id = :targetCollectionId, updated_at = :now
        WHERE collection_id = :sourceCollectionId AND protection_scope = 'STANDARD'
        """
    )
    suspend fun reassignCollectionItems(
        sourceCollectionId: String,
        targetCollectionId: String?,
        now: Long
    )

    @Query(
        """
        UPDATE content_items
        SET deleted_at = :now, collection_id = NULL, updated_at = :now
        WHERE collection_id = :sourceCollectionId
          AND protection_scope = 'STANDARD'
          AND deleted_at IS NULL
        """
    )
    suspend fun trashCollectionItems(sourceCollectionId: String, now: Long)

    @Query("UPDATE content_items SET pinned = :pinned, expires_at = :expiresAt, updated_at = :now WHERE id = :id")
    suspend fun updatePinned(id: String, pinned: Boolean, expiresAt: Long?, now: Long)

    @Query("UPDATE content_items SET favorite = :favorite, updated_at = :now WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean, now: Long)

    @Query("UPDATE content_items SET archived = :archived, updated_at = :now WHERE id = :id")
    suspend fun updateArchived(id: String, archived: Boolean, now: Long)

    @Query("UPDATE content_items SET deleted_at = :deletedAt, updated_at = :now WHERE id = :id")
    suspend fun updateDeletedAt(id: String, deletedAt: Long?, now: Long)

    @Query("UPDATE content_items SET last_accessed_at = :now WHERE id = :id")
    suspend fun updateLastAccessed(id: String, now: Long)

    @Query(
        """
        UPDATE content_items
        SET deleted_at = :now, updated_at = :now
        WHERE content_type = 'CLIPBOARD'
          AND protection_scope = 'STANDARD'
          AND deleted_at IS NULL
          AND archived = 0
          AND pinned = 0
          AND expires_at IS NOT NULL
          AND expires_at <= :now
        """
    )
    suspend fun expireUnpinnedItems(now: Long): Int

    @Query(
        """
        UPDATE content_items
        SET expires_at = CASE
            WHEN :retentionDays <= 0 OR pinned = 1 THEN NULL
            ELSE created_at + (:retentionDays * 86400000)
        END
        WHERE content_type = 'CLIPBOARD'
          AND protection_scope = 'STANDARD'
          AND deleted_at IS NULL
        """
    )
    suspend fun recalculateClipboardExpirations(retentionDays: Int)

    @Query(
        """
        DELETE FROM content_items
        WHERE content_type = 'CLIPBOARD'
          AND protection_scope = 'STANDARD'
          AND deleted_at IS NOT NULL
        """
    )
    suspend fun emptyClipboardTrash(): Int

    @Transaction
    @Query(
        """
        SELECT * FROM content_items ci
        WHERE ci.content_type = 'CLIPBOARD'
          AND ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND ci.archived = 0
          AND (
              ci.rowid IN (
                  SELECT docid FROM content_items_fts
                  WHERE content_items_fts MATCH :ftsQuery
              )
              OR ci.title LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :escapedLike || '%' ESCAPE '\'
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  JOIN tags t ON tx.tag_id = t.id
                  WHERE tx.item_id = ci.id AND t.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
              OR EXISTS (
                  SELECT 1 FROM collections c
                  WHERE c.id = ci.collection_id AND c.name LIKE '%' || :escapedLike || '%' ESCAPE '\'
              )
          )
        ORDER BY ci.updated_at DESC
        """
    )
    suspend fun searchActiveClipboardFtsWithDetails(
        ftsQuery: String,
        escapedLike: String
    ): List<ContentItemWithDetails>

    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        LEFT JOIN item_tag_cross_ref xref ON ci.id = xref.item_id
        LEFT JOIN tags t ON xref.tag_id = t.id
        WHERE ci.content_type = 'CLIPBOARD'
          AND ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND ci.archived = 0
          AND (
              ci.title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :escapedQuery || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :escapedQuery || '%' ESCAPE '\'
              OR t.name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
          )
        ORDER BY ci.updated_at DESC
        """
    )
    suspend fun searchActiveClipboardWithDetails(escapedQuery: String): List<ContentItemWithDetails>

    @Query("DELETE FROM content_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM content_items WHERE protection_scope = 'STANDARD' ORDER BY updated_at DESC")
    suspend fun getAllStandardSnapshot(): List<ContentItemEntity>

    @Query("SELECT COUNT(*) FROM content_items WHERE protection_scope = 'STANDARD' AND deleted_at IS NULL AND archived = 0")
    suspend fun getActiveStandardCountSnapshot(): Int

    @Query(
        """
        SELECT * FROM content_items
        WHERE protection_scope = 'STANDARD'
          AND deleted_at IS NULL
          AND archived = 0
        ORDER BY pinned DESC, last_accessed_at DESC, updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getWidgetStandardItemsSnapshot(limit: Int): List<ContentItemEntity>
    @Query(
        """
        SELECT * FROM content_items
        WHERE protection_scope = 'STANDARD' AND deleted_at IS NOT NULL
        """
    )
    suspend fun getTrashedStandardSnapshot(): List<ContentItemEntity>

    @Query(
        """
        DELETE FROM content_items
        WHERE protection_scope = 'STANDARD' AND deleted_at IS NOT NULL
        """
    )
    suspend fun emptyAllStandardTrash(): Int

    @Query("DELETE FROM content_items WHERE protection_scope = 'STANDARD'")
    suspend fun deleteAllStandardItems(): Int
}
