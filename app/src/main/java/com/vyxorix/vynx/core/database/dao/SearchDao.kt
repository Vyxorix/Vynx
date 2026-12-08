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
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.SearchHistoryEntity
import com.vyxorix.vynx.core.database.entity.TemplateEntity
import com.vyxorix.vynx.core.database.model.ContentItemWithDetails
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Universal Search queries and local search history.
 * Every content query strictly enforces `protection_scope = 'STANDARD'` and `deleted_at IS NULL`.
 */
@Dao
interface SearchDao {

    @Query("SELECT * FROM search_history ORDER BY searched_at DESC LIMIT :limit")
    fun observeRecentSearches(limit: Int): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun upsertSearchHistory(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE normalized_query = :normalizedQuery")
    suspend fun deleteSearchHistory(normalizedQuery: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query(
        """
        DELETE FROM search_history
        WHERE normalized_query NOT IN (
            SELECT normalized_query FROM search_history
            ORDER BY searched_at DESC
            LIMIT :keepCount
        )
        """
    )
    suspend fun trimSearchHistory(keepCount: Int)

    @Query(
        """
        SELECT * FROM collections
        WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR description LIKE '%' || :escapedQuery || '%' ESCAPE '\'
        ORDER BY pinned DESC, favorite DESC, sort_order ASC, name ASC
        LIMIT :limit
        """
    )
    fun observeMatchingCollections(escapedQuery: String, limit: Int): Flow<List<CollectionEntity>>

    @Query(
        """
        SELECT * FROM collections
        WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR description LIKE '%' || :escapedQuery || '%' ESCAPE '\'
        ORDER BY pinned DESC, favorite DESC, sort_order ASC, name ASC
        LIMIT :limit
        """
    )
    suspend fun findMatchingCollections(escapedQuery: String, limit: Int): List<CollectionEntity>

    @Query(
        """
        SELECT * FROM templates
        WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR content LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR category LIKE '%' || :escapedQuery || '%' ESCAPE '\'
        ORDER BY pinned DESC, favorite DESC, updated_at DESC
        LIMIT :limit
        """
    )
    fun observeMatchingTemplates(escapedQuery: String, limit: Int): Flow<List<TemplateEntity>>

    @Query(
        """
        SELECT * FROM templates
        WHERE name LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR content LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR category LIKE '%' || :escapedQuery || '%' ESCAPE '\'
        ORDER BY pinned DESC, favorite DESC, updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun findMatchingTemplates(escapedQuery: String, limit: Int): List<TemplateEntity>

    /**
     * Browse query used when no text query is supplied, but filters (type/collection/tag/archived) are active.
     */
    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
        ORDER BY ci.pinned DESC, ci.updated_at DESC
        LIMIT :limit
        """
    )
    fun observeFilteredCandidates(
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
        ORDER BY ci.pinned DESC, ci.updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getFilteredCandidates(
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): List<ContentItemWithDetails>

    /**
     * Indexed search combining FTS4 content matching with collection, tag, and substring fallback.
     * `:ftsQuery` MUST be a non-empty valid FTS4 MATCH expression.
     */
    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        LEFT JOIN collections c ON ci.collection_id = c.id
        LEFT JOIN item_tag_cross_ref xref ON ci.id = xref.item_id
        LEFT JOIN tags t ON xref.tag_id = t.id
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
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
              OR ci.title LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.language_label LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR c.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR t.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
          )
        ORDER BY ci.updated_at DESC
        LIMIT :limit
        """
    )
    fun observeFtsAndMetadataCandidates(
        ftsQuery: String,
        primaryEscapedToken: String,
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        LEFT JOIN collections c ON ci.collection_id = c.id
        LEFT JOIN item_tag_cross_ref xref ON ci.id = xref.item_id
        LEFT JOIN tags t ON xref.tag_id = t.id
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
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
              OR ci.title LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.language_label LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR c.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR t.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
          )
        ORDER BY ci.updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getFtsAndMetadataCandidates(
        ftsQuery: String,
        primaryEscapedToken: String,
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): List<ContentItemWithDetails>

    /**
     * Substring search fallback used when query contains only symbols/punctuation with no FTS tokens.
     */
    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        LEFT JOIN collections c ON ci.collection_id = c.id
        LEFT JOIN item_tag_cross_ref xref ON ci.id = xref.item_id
        LEFT JOIN tags t ON xref.tag_id = t.id
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
          AND (
              ci.title LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.language_label LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR c.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR t.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
          )
        ORDER BY ci.updated_at DESC
        LIMIT :limit
        """
    )
    fun observeSubstringCandidates(
        primaryEscapedToken: String,
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): Flow<List<ContentItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT ci.* FROM content_items ci
        LEFT JOIN collections c ON ci.collection_id = c.id
        LEFT JOIN item_tag_cross_ref xref ON ci.id = xref.item_id
        LEFT JOIN tags t ON xref.tag_id = t.id
        WHERE ci.protection_scope = 'STANDARD'
          AND ci.deleted_at IS NULL
          AND (:includeArchived = 1 OR ci.archived = 0)
          AND (:useContentTypeFilter = 0 OR ci.content_type IN (:contentTypes))
          AND (
              :collectionFilterMode = 0
              OR (:collectionFilterMode = 1 AND ci.collection_id IS NULL)
              OR (:collectionFilterMode = 2 AND ci.collection_id = :collectionId)
          )
          AND (
              :useTagFilter = 0
              OR EXISTS (
                  SELECT 1 FROM item_tag_cross_ref tx
                  WHERE tx.item_id = ci.id AND tx.tag_id = :tagId
              )
          )
          AND (
              ci.title LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.text_content LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.source LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR ci.language_label LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR c.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
              OR t.name LIKE '%' || :primaryEscapedToken || '%' ESCAPE '\'
          )
        ORDER BY ci.updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getSubstringCandidates(
        primaryEscapedToken: String,
        includeArchived: Int,
        useContentTypeFilter: Int,
        contentTypes: List<String>,
        collectionFilterMode: Int,
        collectionId: String,
        useTagFilter: Int,
        tagId: String,
        limit: Int
    ): List<ContentItemWithDetails>
}
