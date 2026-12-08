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

package com.vyxorix.vynx.feature.collections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.domain.model.CollectionDeleteStrategy
import com.vyxorix.vynx.domain.model.CollectionSummary
import com.vyxorix.vynx.domain.model.OrganizationFilter
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.TagSummary
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CollectionsUiState(
    val isLoading: Boolean = true,
    val currentCollectionId: String? = null,
    val breadcrumbs: List<WorkspaceCollection> = emptyList(),
    val childCollections: List<CollectionSummary> = emptyList(),
    val allCollections: List<CollectionSummary> = emptyList(),
    val tags: List<TagSummary> = emptyList(),
    val entries: List<WorkspaceEntry> = emptyList(),
    val selectedFilter: OrganizationFilter = OrganizationFilter.ALL,
    val selectedTagId: String? = null,
    val sortOrder: SortOrder = SortOrder.UPDATED_DESC,
    val compactView: Boolean = false,
    val selectedItemIds: Set<String> = emptySet(),
    val errorMessage: String? = null
)

sealed interface CollectionsUiEvent {
    data class ShowMessage(
        val message: String,
        val undoTrashIds: List<String> = emptyList()
    ) : CollectionsUiEvent
}

private data class OrganizationQueryParams(
    val currentCollectionId: String?,
    val filter: OrganizationFilter,
    val tagId: String?,
    val sortOrder: SortOrder,
    val compactView: Boolean
)

/**
 * ViewModel for Notes, Code Snippets, Nested Collections, Tags, and Bulk Organization.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CollectionsViewModel(
    private val organizationRepository: WorkspaceOrganizationRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val currentCollectionId = MutableStateFlow<String?>(null)
    private val selectedFilter = MutableStateFlow(OrganizationFilter.ALL)
    private val selectedTagId = MutableStateFlow<String?>(null)
    private val sortOrderOverride = MutableStateFlow<SortOrder?>(null)
    private val selectedItemIds = MutableStateFlow<Set<String>>(emptySet())

    private val _events = MutableSharedFlow<CollectionsUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<CollectionsUiEvent> = _events.asSharedFlow()

    private val queryParams = combine(
        currentCollectionId,
        selectedFilter,
        selectedTagId,
        sortOrderOverride,
        preferencesRepository.userPreferences
    ) { collectionId, filter, tagId, overrideSort, prefs ->
        OrganizationQueryParams(
            currentCollectionId = collectionId,
            filter = filter,
            tagId = tagId,
            sortOrder = overrideSort ?: prefs.defaultSortOrder,
            compactView = prefs.compactViewEnabled
        )
    }.distinctUntilChanged()

    private val entriesFlow = queryParams.flatMapLatest { params ->
        organizationRepository.observeEntries(
            collectionId = params.currentCollectionId,
            filter = params.filter,
            sortOrder = params.sortOrder,
            tagId = params.tagId
        ).map { entries -> params to entries }
    }

    val uiState: StateFlow<CollectionsUiState> = combine(
        entriesFlow,
        organizationRepository.observeCollectionSummaries(),
        organizationRepository.observeTagSummaries(),
        selectedItemIds
    ) { (params, entries), allCollections, tags, selectedIds ->
        val activeCollectionMap = allCollections.associateBy { it.collection.id }
        val breadcrumbs = buildBreadcrumbs(params.currentCollectionId, activeCollectionMap)
        val childFolders = allCollections.filter {
            it.collection.parentId == params.currentCollectionId
        }
        val validSelected = if (selectedIds.isEmpty()) {
            emptySet()
        } else {
            val visibleIds = entries.mapTo(HashSet(entries.size)) { it.item.id }
            selectedIds.intersect(visibleIds)
        }

        CollectionsUiState(
            isLoading = false,
            currentCollectionId = params.currentCollectionId,
            breadcrumbs = breadcrumbs,
            childCollections = childFolders,
            allCollections = allCollections,
            tags = tags,
            entries = entries,
            selectedFilter = params.filter,
            selectedTagId = params.tagId,
            sortOrder = params.sortOrder,
            compactView = params.compactView,
            selectedItemIds = validSelected
        )
    }
        .catch { throwable ->
            emit(
                CollectionsUiState(
                    isLoading = false,
                    errorMessage = throwable.message ?: "Unable to load collections."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CollectionsUiState()
        )

    fun openCollection(collectionId: String?) {
        currentCollectionId.value = collectionId
        selectedItemIds.value = emptySet()
    }

    fun navigateUp() {
        val currentId = currentCollectionId.value ?: return
        val parentId = uiState.value.allCollections
            .firstOrNull { it.collection.id == currentId }
            ?.collection
            ?.parentId
        currentCollectionId.value = parentId
        selectedItemIds.value = emptySet()
    }

    fun selectFilter(filter: OrganizationFilter) {
        selectedFilter.value = filter
        if (filter != OrganizationFilter.ALL) {
            currentCollectionId.value = null
        }
        selectedItemIds.value = emptySet()
    }

    fun selectTagFilter(tagId: String?) {
        selectedTagId.value = if (selectedTagId.value == tagId) null else tagId
        selectedItemIds.value = emptySet()
    }

    fun cycleSortOrder() {
        val entries = SortOrder.entries
        val current = uiState.value.sortOrder
        val next = entries[(entries.indexOf(current) + 1) % entries.size]
        sortOrderOverride.value = next
    }

    fun toggleSelection(itemId: String) {
        selectedItemIds.value = if (itemId in selectedItemIds.value) {
            selectedItemIds.value - itemId
        } else {
            selectedItemIds.value + itemId
        }
    }

    fun clearSelection() {
        selectedItemIds.value = emptySet()
    }

    fun saveCollection(
        id: String?,
        name: String,
        description: String,
        parentId: String?,
        colorHex: Long?,
        iconName: String?,
        pinned: Boolean,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            organizationRepository.saveCollection(
                id = id,
                name = name,
                description = description,
                parentId = parentId,
                colorHex = colorHex,
                iconName = iconName,
                pinned = pinned,
                favorite = favorite
            )
            _events.emit(
                CollectionsUiEvent.ShowMessage(
                    if (id == null) "Folder created" else "Folder updated"
                )
            )
        }
    }

    fun reorderCollection(id: String, moveUp: Boolean) {
        viewModelScope.launch {
            organizationRepository.reorderCollection(id, moveUp)
        }
    }

    fun deleteCollection(collectionId: String, strategy: CollectionDeleteStrategy) {
        viewModelScope.launch {
            if (currentCollectionId.value == collectionId) {
                navigateUp()
            }
            organizationRepository.deleteCollectionSafely(collectionId, strategy)
            _events.emit(CollectionsUiEvent.ShowMessage("Folder deleted"))
        }
    }

    fun bulkMoveToCollection(targetCollectionId: String?) {
        val ids = selectedItemIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            organizationRepository.moveItemsToCollection(ids, targetCollectionId)
            selectedItemIds.value = emptySet()
            _events.emit(CollectionsUiEvent.ShowMessage("Moved ${ids.size} item(s)"))
        }
    }

    fun bulkAddTags(tagNames: List<String>) {
        val ids = selectedItemIds.value.toList()
        if (ids.isEmpty() || tagNames.isEmpty()) return
        viewModelScope.launch {
            organizationRepository.addTagsToItems(ids, tagNames)
            selectedItemIds.value = emptySet()
            _events.emit(CollectionsUiEvent.ShowMessage("Tagged ${ids.size} item(s)"))
        }
    }

    fun bulkArchive(archived: Boolean) {
        val ids = selectedItemIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            organizationRepository.bulkSetArchived(ids, archived)
            selectedItemIds.value = emptySet()
            _events.emit(
                CollectionsUiEvent.ShowMessage(
                    if (archived) "Archived ${ids.size} item(s)" else "Unarchived ${ids.size} item(s)"
                )
            )
        }
    }

    fun bulkMoveToTrash() {
        val ids = selectedItemIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            organizationRepository.bulkMoveToTrash(ids)
            selectedItemIds.value = emptySet()
            _events.emit(
                CollectionsUiEvent.ShowMessage(
                    message = "Moved ${ids.size} item(s) to Trash",
                    undoTrashIds = ids
                )
            )
        }
    }

    fun restoreItems(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { organizationRepository.restoreFromTrash(it) }
            _events.emit(CollectionsUiEvent.ShowMessage("Restored"))
        }
    }

    fun deleteItemPermanently(id: String) {
        viewModelScope.launch {
            organizationRepository.deletePermanently(id)
            _events.emit(CollectionsUiEvent.ShowMessage("Deleted permanently"))
        }
    }

    fun createTag(name: String) {
        viewModelScope.launch {
            organizationRepository.createTag(name)
            _events.emit(CollectionsUiEvent.ShowMessage("Tag saved"))
        }
    }

    fun renameTag(id: String, newName: String) {
        viewModelScope.launch {
            val ok = organizationRepository.renameTag(id, newName)
            _events.emit(
                CollectionsUiEvent.ShowMessage(
                    if (ok) "Tag renamed" else "Tag name already exists or invalid"
                )
            )
        }
    }

    fun deleteTag(id: String) {
        viewModelScope.launch {
            if (selectedTagId.value == id) selectedTagId.value = null
            organizationRepository.deleteTag(id)
            _events.emit(CollectionsUiEvent.ShowMessage("Tag deleted"))
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(CollectionsUiEvent.ShowMessage(message))
        }
    }

    private fun buildBreadcrumbs(
        collectionId: String?,
        map: Map<String, CollectionSummary>
    ): List<WorkspaceCollection> {
        val chain = mutableListOf<WorkspaceCollection>()
        var cursorId = collectionId
        val visited = mutableSetOf<String>()
        while (cursorId != null && visited.add(cursorId)) {
            val summary = map[cursorId] ?: break
            chain.add(summary.collection)
            cursorId = summary.collection.parentId
        }
        return chain.reversed()
    }

    class Factory(
        private val organizationRepository: WorkspaceOrganizationRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollectionsViewModel(organizationRepository, preferencesRepository) as T
        }
    }
}
