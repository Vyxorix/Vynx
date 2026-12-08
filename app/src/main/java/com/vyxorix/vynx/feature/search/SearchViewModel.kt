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

package com.vyxorix.vynx.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.domain.model.SearchCollectionFilter
import com.vyxorix.vynx.domain.model.SearchContentTypeFilter
import com.vyxorix.vynx.domain.model.SearchHistoryItem
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.model.SearchResults
import com.vyxorix.vynx.domain.model.SearchSortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.repository.SearchRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val contentTypeFilter: SearchContentTypeFilter = SearchContentTypeFilter.ALL,
    val collectionFilter: SearchCollectionFilter = SearchCollectionFilter.All,
    val tagId: String? = null,
    val includeArchived: Boolean = false,
    val sortOrder: SearchSortOrder = SearchSortOrder.RELEVANCE,
    val isLoading: Boolean = false,
    val results: SearchResults = SearchResults(),
    val recentSearches: List<SearchHistoryItem> = emptyList(),
    val collections: List<WorkspaceCollection> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val searchHistoryEnabled: Boolean = true,
    val compactView: Boolean = false,
    val errorMessage: String? = null
) {
    val request: SearchQueryRequest
        get() = SearchQueryRequest(
            query = query,
            contentTypeFilter = contentTypeFilter,
            collectionFilter = collectionFilter,
            tagId = tagId,
            includeArchived = includeArchived,
            sortOrder = sortOrder
        )

    val isExecutable: Boolean
        get() = request.isExecutable
}

private data class SearchFilterState(
    val contentTypeFilter: SearchContentTypeFilter = SearchContentTypeFilter.ALL,
    val collectionFilter: SearchCollectionFilter = SearchCollectionFilter.All,
    val tagId: String? = null,
    val includeArchived: Boolean = false,
    val sortOrder: SearchSortOrder = SearchSortOrder.RELEVANCE
)

private sealed interface SearchEmission {
    data object Idle : SearchEmission
    data object Loading : SearchEmission
    data class Ready(val results: SearchResults) : SearchEmission
    data class Failure(val message: String) : SearchEmission
}

/**
 * ViewModel driving Universal Search queries, combined filters, sorting, and search history.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val searchRepository: SearchRepository,
    preferencesRepository: UserPreferencesRepository,
    debounceMillis: Long = 120L
) : ViewModel() {

    private val queryInput = MutableStateFlow("")
    private val filterState = MutableStateFlow(SearchFilterState())

    private val debouncedQuery: Flow<String> = if (debounceMillis > 0L) {
        queryInput.debounce(debounceMillis).distinctUntilChanged()
    } else {
        queryInput
    }

    private val debouncedRequest: Flow<SearchQueryRequest> = combine(
        debouncedQuery,
        filterState
    ) { query, filters ->
        SearchQueryRequest(
            query = query,
            contentTypeFilter = filters.contentTypeFilter,
            collectionFilter = filters.collectionFilter,
            tagId = filters.tagId,
            includeArchived = filters.includeArchived,
            sortOrder = filters.sortOrder
        )
    }.distinctUntilChanged()

    private val searchResultsFlow: Flow<SearchEmission> = debouncedRequest
        .flatMapLatest { request ->
            if (!request.isExecutable) {
                flowOf<SearchEmission>(SearchEmission.Idle)
            } else {
                searchRepository.observeSearchResults(request)
                    .map<SearchResults, SearchEmission> { SearchEmission.Ready(it) }
                    .onStart { emit(SearchEmission.Loading) }
                    .catch { throwable ->
                        emit(SearchEmission.Failure(throwable.message ?: "Search failed"))
                    }
            }
        }

    private val metadataFlow = combine(
        searchRepository.observeRecentSearches(),
        searchRepository.observeCollections(),
        searchRepository.observeTags(),
        preferencesRepository.userPreferences
    ) { history, collections, tags, prefs ->
        MetadataSnapshot(
            recentSearches = history,
            collections = collections,
            tags = tags,
            preferences = prefs
        )
    }

    val uiState: StateFlow<SearchUiState> = combine(
        queryInput,
        filterState,
        searchResultsFlow,
        metadataFlow
    ) { query, filters, emission, meta ->
        val (loading, results, error) = when (emission) {
            SearchEmission.Idle -> Triple(false, SearchResults(), null)
            SearchEmission.Loading -> Triple(true, SearchResults(), null)
            is SearchEmission.Ready -> Triple(false, emission.results, null)
            is SearchEmission.Failure -> Triple(false, SearchResults(), emission.message)
        }
        SearchUiState(
            query = query,
            contentTypeFilter = filters.contentTypeFilter,
            collectionFilter = filters.collectionFilter,
            tagId = filters.tagId,
            includeArchived = filters.includeArchived,
            sortOrder = filters.sortOrder,
            isLoading = loading,
            results = results,
            recentSearches = meta.recentSearches,
            collections = meta.collections,
            tags = meta.tags,
            searchHistoryEnabled = meta.preferences.searchHistoryEnabled,
            compactView = meta.preferences.compactViewEnabled,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState()
    )

    fun updateQuery(query: String) {
        queryInput.value = query
    }

    fun selectContentTypeFilter(filter: SearchContentTypeFilter) {
        filterState.value = filterState.value.copy(contentTypeFilter = filter)
    }

    fun selectCollectionFilter(filter: SearchCollectionFilter) {
        filterState.value = filterState.value.copy(collectionFilter = filter)
    }

    fun filterByMatchedCollection(collectionId: String) {
        queryInput.value = ""
        filterState.value = filterState.value.copy(
            collectionFilter = SearchCollectionFilter.Specific(collectionId)
        )
    }

    fun selectTagFilter(tagId: String?) {
        filterState.value = filterState.value.copy(tagId = tagId)
    }

    fun toggleIncludeArchived() {
        val current = filterState.value
        filterState.value = current.copy(includeArchived = !current.includeArchived)
    }

    fun selectSortOrder(sortOrder: SearchSortOrder) {
        filterState.value = filterState.value.copy(sortOrder = sortOrder)
    }

    fun resetFilters() {
        filterState.value = SearchFilterState(sortOrder = filterState.value.sortOrder)
    }

    fun clearAll() {
        queryInput.value = ""
        filterState.value = SearchFilterState(sortOrder = filterState.value.sortOrder)
    }

    fun submitSearch() {
        val currentQuery = queryInput.value.trim()
        val historyEnabled = uiState.value.searchHistoryEnabled
        if (historyEnabled && currentQuery.isNotEmpty()) {
            viewModelScope.launch {
                searchRepository.recordSearchQuery(currentQuery)
            }
        }
    }

    fun applyRecentSearch(query: String) {
        queryInput.value = query
        if (uiState.value.searchHistoryEnabled && query.isNotBlank()) {
            viewModelScope.launch {
                searchRepository.recordSearchQuery(query)
            }
        }
    }

    fun removeSearchHistoryItem(query: String) {
        viewModelScope.launch {
            searchRepository.removeSearchHistoryItem(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            searchRepository.clearSearchHistory()
        }
    }

    private data class MetadataSnapshot(
        val recentSearches: List<SearchHistoryItem>,
        val collections: List<WorkspaceCollection>,
        val tags: List<Tag>,
        val preferences: UserPreferences
    )

    class Factory(
        private val searchRepository: SearchRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(searchRepository, preferencesRepository) as T
        }
    }
}
