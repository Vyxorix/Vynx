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

import com.vyxorix.vynx.domain.model.SearchHistoryItem
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.model.SearchResults
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for Universal Search and local search history.
 */
interface SearchRepository {

    fun observeSearchResults(request: SearchQueryRequest): Flow<SearchResults>

    suspend fun searchOnce(request: SearchQueryRequest): SearchResults

    fun observeRecentSearches(limit: Int = 12): Flow<List<SearchHistoryItem>>

    fun observeCollections(): Flow<List<WorkspaceCollection>>

    fun observeTags(): Flow<List<Tag>>

    suspend fun recordSearchQuery(query: String)

    suspend fun removeSearchHistoryItem(query: String)

    suspend fun clearSearchHistory()
}
