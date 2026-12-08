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
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.database.entity.SearchHistoryEntity
import com.vyxorix.vynx.core.database.model.ContentItemWithDetails
import com.vyxorix.vynx.data.local.toDomain
import com.vyxorix.vynx.data.local.toWorkspaceEntry
import com.vyxorix.vynx.data.search.SearchQueryUtils
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SearchCollectionFilter
import com.vyxorix.vynx.domain.model.SearchContentTypeFilter
import com.vyxorix.vynx.domain.model.SearchHistoryItem
import com.vyxorix.vynx.domain.model.SearchHit
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.model.SearchResults
import com.vyxorix.vynx.domain.model.SearchSortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.repository.SearchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Room + FTS4-backed Universal Search repository with strict Vault isolation.
 */
class SearchRepositoryImpl(
    private val database: VynxDatabase,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider
) : SearchRepository {

    private val searchDao = database.searchDao()
    private val collectionDao = database.collectionDao()
    private val tagDao = database.tagDao()

    override fun observeSearchResults(request: SearchQueryRequest): Flow<SearchResults> {
        if (!request.isExecutable) {
            return flowOf(SearchResults())
        }

        val normalizedQuery = SearchQueryUtils.normalizeQuery(request.query)
        val tokens = SearchQueryUtils.extractTokens(normalizedQuery)
        val params = buildSqlFilterParams(request)

        val candidatesFlow: Flow<List<ContentItemWithDetails>> = when {
            normalizedQuery.isBlank() -> searchDao.observeFilteredCandidates(
                includeArchived = params.includeArchived,
                useContentTypeFilter = params.useContentTypeFilter,
                contentTypes = params.contentTypes,
                collectionFilterMode = params.collectionFilterMode,
                collectionId = params.collectionId,
                useTagFilter = params.useTagFilter,
                tagId = params.tagId,
                limit = MAX_CANDIDATES
            )
            else -> {
                val primaryEscaped = SearchQueryUtils.escapeLike(tokens.firstOrNull() ?: normalizedQuery)
                val ftsQuery = SearchQueryUtils.buildFtsOrQuery(normalizedQuery)
                if (ftsQuery != null) {
                    searchDao.observeFtsAndMetadataCandidates(
                        ftsQuery = ftsQuery,
                        primaryEscapedToken = primaryEscaped,
                        includeArchived = params.includeArchived,
                        useContentTypeFilter = params.useContentTypeFilter,
                        contentTypes = params.contentTypes,
                        collectionFilterMode = params.collectionFilterMode,
                        collectionId = params.collectionId,
                        useTagFilter = params.useTagFilter,
                        tagId = params.tagId,
                        limit = MAX_CANDIDATES
                    )
                } else {
                    searchDao.observeSubstringCandidates(
                        primaryEscapedToken = primaryEscaped,
                        includeArchived = params.includeArchived,
                        useContentTypeFilter = params.useContentTypeFilter,
                        contentTypes = params.contentTypes,
                        collectionFilterMode = params.collectionFilterMode,
                        collectionId = params.collectionId,
                        useTagFilter = params.useTagFilter,
                        tagId = params.tagId,
                        limit = MAX_CANDIDATES
                    )
                }
            }
        }

        val collectionsFlow = if (normalizedQuery.isBlank() || request.hasActiveFilters) {
            flowOf(emptyList())
        } else {
            val escaped = SearchQueryUtils.escapeLike(normalizedQuery)
            searchDao.observeMatchingCollections(escapedQuery = escaped, limit = MAX_COLLECTION_HITS)
                .map { entities -> entities.map { it.toDomain() } }
        }

        val templatesFlow = if (
            normalizedQuery.isBlank() ||
            (request.contentTypeFilter != SearchContentTypeFilter.ALL &&
                request.contentTypeFilter != SearchContentTypeFilter.TEMPLATES)
        ) {
            flowOf(emptyList())
        } else {
            val escaped = SearchQueryUtils.escapeLike(normalizedQuery)
            searchDao.observeMatchingTemplates(escapedQuery = escaped, limit = MAX_TEMPLATE_HITS)
                .map { entities -> entities.map { it.toDomain() } }
        }

        return combine(
            candidatesFlow,
            collectionsFlow,
            templatesFlow
        ) { candidates, matchingCollections, matchingTemplates ->
            processResults(
                candidates = candidates,
                matchingCollections = matchingCollections,
                matchingTemplates = matchingTemplates,
                normalizedQuery = normalizedQuery,
                tokens = tokens,
                sortOrder = request.sortOrder
            )
        }.flowOn(dispatchers.default)
    }

    override suspend fun searchOnce(request: SearchQueryRequest): SearchResults =
        withContext(dispatchers.io) {
            if (!request.isExecutable) {
                return@withContext SearchResults()
            }

            val normalizedQuery = SearchQueryUtils.normalizeQuery(request.query)
            val tokens = SearchQueryUtils.extractTokens(normalizedQuery)
            val params = buildSqlFilterParams(request)

            val candidates = when {
                normalizedQuery.isBlank() -> searchDao.getFilteredCandidates(
                    includeArchived = params.includeArchived,
                    useContentTypeFilter = params.useContentTypeFilter,
                    contentTypes = params.contentTypes,
                    collectionFilterMode = params.collectionFilterMode,
                    collectionId = params.collectionId,
                    useTagFilter = params.useTagFilter,
                    tagId = params.tagId,
                    limit = MAX_CANDIDATES
                )
                else -> {
                    val primaryEscaped = SearchQueryUtils.escapeLike(tokens.firstOrNull() ?: normalizedQuery)
                    val ftsQuery = SearchQueryUtils.buildFtsOrQuery(normalizedQuery)
                    if (ftsQuery != null) {
                        searchDao.getFtsAndMetadataCandidates(
                            ftsQuery = ftsQuery,
                            primaryEscapedToken = primaryEscaped,
                            includeArchived = params.includeArchived,
                            useContentTypeFilter = params.useContentTypeFilter,
                            contentTypes = params.contentTypes,
                            collectionFilterMode = params.collectionFilterMode,
                            collectionId = params.collectionId,
                            useTagFilter = params.useTagFilter,
                            tagId = params.tagId,
                            limit = MAX_CANDIDATES
                        )
                    } else {
                        searchDao.getSubstringCandidates(
                            primaryEscapedToken = primaryEscaped,
                            includeArchived = params.includeArchived,
                            useContentTypeFilter = params.useContentTypeFilter,
                            contentTypes = params.contentTypes,
                            collectionFilterMode = params.collectionFilterMode,
                            collectionId = params.collectionId,
                            useTagFilter = params.useTagFilter,
                            tagId = params.tagId,
                            limit = MAX_CANDIDATES
                        )
                    }
                }
            }

            val matchingCollections = if (normalizedQuery.isBlank() || request.hasActiveFilters) {
                emptyList()
            } else {
                searchDao.findMatchingCollections(
                    escapedQuery = SearchQueryUtils.escapeLike(normalizedQuery),
                    limit = MAX_COLLECTION_HITS
                ).map { it.toDomain() }
            }

            val matchingTemplates = if (
                normalizedQuery.isBlank() ||
                (request.contentTypeFilter != SearchContentTypeFilter.ALL &&
                    request.contentTypeFilter != SearchContentTypeFilter.TEMPLATES)
            ) {
                emptyList()
            } else {
                searchDao.findMatchingTemplates(
                    escapedQuery = SearchQueryUtils.escapeLike(normalizedQuery),
                    limit = MAX_TEMPLATE_HITS
                ).map { it.toDomain() }
            }

            withContext(dispatchers.default) {
                processResults(
                    candidates = candidates,
                    matchingCollections = matchingCollections,
                    matchingTemplates = matchingTemplates,
                    normalizedQuery = normalizedQuery,
                    tokens = tokens,
                    sortOrder = request.sortOrder
                )
            }
        }

    override fun observeRecentSearches(limit: Int): Flow<List<SearchHistoryItem>> =
        searchDao.observeRecentSearches(limit).map { entities ->
            entities.map { entity ->
                SearchHistoryItem(
                    query = entity.query,
                    searchedAt = entity.searchedAt
                )
            }
        }

    override fun observeCollections(): Flow<List<WorkspaceCollection>> =
        collectionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeTags(): Flow<List<Tag>> =
        tagDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun recordSearchQuery(query: String) {
        val trimmed = SearchQueryUtils.normalizeQuery(query)
        if (trimmed.isEmpty()) return
        val normalized = trimmed.lowercase()
        val now = timeProvider.nowMillis()
        database.withTransaction {
            searchDao.upsertSearchHistory(
                SearchHistoryEntity(
                    normalizedQuery = normalized,
                    query = trimmed,
                    searchedAt = now
                )
            )
            searchDao.trimSearchHistory(MAX_HISTORY_ITEMS)
        }
    }

    override suspend fun removeSearchHistoryItem(query: String) {
        val normalized = SearchQueryUtils.normalizeQuery(query).lowercase()
        if (normalized.isEmpty()) return
        searchDao.deleteSearchHistory(normalized)
    }

    override suspend fun clearSearchHistory() {
        searchDao.clearSearchHistory()
    }

    private fun processResults(
        candidates: List<ContentItemWithDetails>,
        matchingCollections: List<WorkspaceCollection>,
        matchingTemplates: List<WorkspaceTemplate>,
        normalizedQuery: String,
        tokens: List<String>,
        sortOrder: SearchSortOrder
    ): SearchResults {
        val hits = candidates
            .asSequence()
            .map { it.toWorkspaceEntry() }
            // Defense-in-depth Vault & Trash isolation
            .filter { entry ->
                entry.item.protectionScope == ProtectionScope.STANDARD &&
                    entry.item.deletedAt == null
            }
            .filter { entry -> SearchQueryUtils.matchesAllTokens(entry, tokens) }
            .map { entry ->
                val (score, matchLabel) = SearchQueryUtils.scoreEntry(
                    entry = entry,
                    normalizedQuery = normalizedQuery,
                    tokens = tokens
                )
                SearchHit(
                    entry = entry,
                    relevanceScore = score,
                    matchSourceLabel = matchLabel
                )
            }
            .sortedWith(hitComparator(sortOrder))
            .toList()

        return SearchResults(
            items = hits,
            matchingCollections = matchingCollections,
            matchingTemplates = matchingTemplates
        )
    }

    private fun hitComparator(sortOrder: SearchSortOrder): Comparator<SearchHit> =
        when (sortOrder) {
            SearchSortOrder.RELEVANCE -> compareByDescending<SearchHit> { it.relevanceScore }
                .thenByDescending { it.entry.item.updatedAt }
                .thenBy { it.entry.item.id }
            SearchSortOrder.UPDATED_DESC -> compareByDescending<SearchHit> { it.entry.item.updatedAt }
                .thenByDescending { it.relevanceScore }
            SearchSortOrder.CREATED_DESC -> compareByDescending<SearchHit> { it.entry.item.createdAt }
                .thenByDescending { it.relevanceScore }
            SearchSortOrder.TITLE_ASC -> compareBy<SearchHit> { it.entry.item.title.lowercase() }
                .thenByDescending { it.entry.item.updatedAt }
        }

    private fun buildSqlFilterParams(request: SearchQueryRequest): SqlFilterParams {
        val useContentTypeFilter = if (request.contentTypeFilter == SearchContentTypeFilter.ALL) 0 else 1
        val contentTypes = if (request.contentTypeFilter == SearchContentTypeFilter.ALL) {
            listOf("NOTE")
        } else {
            request.contentTypeFilter.contentTypes.map { it.name }
        }
        val (collectionMode, collectionId) = when (val filter = request.collectionFilter) {
            SearchCollectionFilter.All -> 0 to ""
            SearchCollectionFilter.Unassigned -> 1 to ""
            is SearchCollectionFilter.Specific -> 2 to filter.collectionId
        }
        val useTagFilter = if (request.tagId.isNullOrBlank()) 0 else 1
        val tagId = request.tagId.orEmpty()
        return SqlFilterParams(
            includeArchived = if (request.includeArchived) 1 else 0,
            useContentTypeFilter = useContentTypeFilter,
            contentTypes = contentTypes,
            collectionFilterMode = collectionMode,
            collectionId = collectionId,
            useTagFilter = useTagFilter,
            tagId = tagId
        )
    }

    private data class SqlFilterParams(
        val includeArchived: Int,
        val useContentTypeFilter: Int,
        val contentTypes: List<String>,
        val collectionFilterMode: Int,
        val collectionId: String,
        val useTagFilter: Int,
        val tagId: String
    )

    private companion object {
        const val MAX_CANDIDATES = 500
        const val MAX_COLLECTION_HITS = 10
        const val MAX_TEMPLATE_HITS = 10
        const val MAX_HISTORY_ITEMS = 20
    }
}
