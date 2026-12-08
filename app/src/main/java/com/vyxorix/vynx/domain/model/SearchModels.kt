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

package com.vyxorix.vynx.domain.model

/**
 * Built-in content type filters for Universal Search.
 */
enum class SearchContentTypeFilter(
    val label: String,
    val contentTypes: List<ContentType>
) {
    ALL("All", emptyList()),
    CLIPBOARD("Clipboard", listOf(ContentType.CLIPBOARD)),
    NOTES("Notes", listOf(ContentType.NOTE, ContentType.MARKDOWN, ContentType.TEXT)),
    CODE("Code", listOf(ContentType.CODE_SNIPPET)),
    URLS("URLs", listOf(ContentType.URL)),
    FILES("Files", listOf(ContentType.DOCUMENT, ContentType.FILE, ContentType.IMAGE)),
    TEMPLATES("Templates", listOf(ContentType.TEMPLATE, ContentType.WORKFLOW))
}

/**
 * Collection filter scope for Universal Search.
 */
sealed interface SearchCollectionFilter {
    data object All : SearchCollectionFilter
    data object Unassigned : SearchCollectionFilter
    data class Specific(val collectionId: String) : SearchCollectionFilter
}

/**
 * Sorting options for Universal Search results.
 */
enum class SearchSortOrder(val label: String) {
    RELEVANCE("Relevance"),
    UPDATED_DESC("Newest updated"),
    CREATED_DESC("Newest created"),
    TITLE_ASC("Title A–Z")
}

/**
 * Query + combined filter parameters for Universal Search.
 */
data class SearchQueryRequest(
    val query: String = "",
    val contentTypeFilter: SearchContentTypeFilter = SearchContentTypeFilter.ALL,
    val collectionFilter: SearchCollectionFilter = SearchCollectionFilter.All,
    val tagId: String? = null,
    val includeArchived: Boolean = false,
    val sortOrder: SearchSortOrder = SearchSortOrder.RELEVANCE
) {
    val hasActiveFilters: Boolean
        get() = contentTypeFilter != SearchContentTypeFilter.ALL ||
            collectionFilter != SearchCollectionFilter.All ||
            tagId != null ||
            includeArchived

    val isExecutable: Boolean
        get() = query.isNotBlank() || hasActiveFilters
}

/**
 * Recent query stored locally in SQLite.
 */
data class SearchHistoryItem(
    val query: String,
    val searchedAt: Long
)

/**
 * Scored workspace item hit returned by Universal Search.
 */
data class SearchHit(
    val entry: WorkspaceEntry,
    val relevanceScore: Int,
    val matchSourceLabel: String
)

/**
 * Aggregated Universal Search results covering workspace items, matching collections, and templates.
 */
data class SearchResults(
    val items: List<SearchHit> = emptyList(),
    val matchingCollections: List<WorkspaceCollection> = emptyList(),
    val matchingTemplates: List<WorkspaceTemplate> = emptyList()
)
