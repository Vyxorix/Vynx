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

package com.vyxorix.vynx.feature.clipboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.domain.model.CaptureResult
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardEntry
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.repository.ClipboardRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ClipboardUiState(
    val isLoading: Boolean = true,
    val entries: List<ClipboardEntry> = emptyList(),
    val collections: List<WorkspaceCollection> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val selectedFilter: ClipboardFilter = ClipboardFilter.ACTIVE,
    val searchQuery: String = "",
    val selectedCollectionId: String? = null,
    val selectedTagId: String? = null,
    val compactView: Boolean = false,
    val retentionDays: Int = UserPreferences.DEFAULT_CLIPBOARD_RETENTION_DAYS,
    val errorMessage: String? = null
)

sealed interface ClipboardUiEvent {
    data class ShowMessage(
        val message: String,
        val undoTrashItemId: String? = null
    ) : ClipboardUiEvent
}

private data class ClipboardQueryParams(
    val filter: ClipboardFilter,
    val query: String,
    val sortOrder: SortOrder,
    val collectionId: String?,
    val tagId: String?,
    val preferences: UserPreferences
)

/**
 * ViewModel coordinating clipboard capture, history filtering, duplicate detection,
 * retention enforcement, and recoverable Trash management.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ClipboardViewModel(
    private val clipboardRepository: ClipboardRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(ClipboardFilter.ACTIVE)
    private val searchQuery = MutableStateFlow("")
    private val selectedCollectionId = MutableStateFlow<String?>(null)
    private val selectedTagId = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<ClipboardUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ClipboardUiEvent> = _events.asSharedFlow()

    private val queryParams = combine(
        selectedFilter,
        searchQuery.debounce(80L),
        selectedCollectionId,
        selectedTagId,
        preferencesRepository.userPreferences
    ) { filter, query, collectionId, tagId, prefs ->
        ClipboardQueryParams(
            filter = filter,
            query = query,
            sortOrder = prefs.defaultSortOrder,
            collectionId = collectionId,
            tagId = tagId,
            preferences = prefs
        )
    }.distinctUntilChanged()

    private val entriesFlow = queryParams.flatMapLatest { params ->
        clipboardRepository.observeEntries(
            filter = params.filter,
            query = params.query,
            sortOrder = params.sortOrder,
            collectionId = params.collectionId,
            tagId = params.tagId
        ).map { entries -> params to entries }
    }

    val uiState: StateFlow<ClipboardUiState> = combine(
        entriesFlow,
        searchQuery,
        clipboardRepository.observeCollections(),
        clipboardRepository.observeTags()
    ) { (params, entries), rawQuery, collections, tags ->
        ClipboardUiState(
            isLoading = false,
            entries = entries,
            collections = collections,
            tags = tags,
            selectedFilter = params.filter,
            searchQuery = rawQuery,
            selectedCollectionId = params.collectionId,
            selectedTagId = params.tagId,
            compactView = params.preferences.compactViewEnabled,
            retentionDays = params.preferences.clipboardRetentionDays,
            errorMessage = null
        )
    }
        .catch { throwable ->
            emit(
                ClipboardUiState(
                    isLoading = false,
                    errorMessage = throwable.message ?: "Failed to load clipboard history."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ClipboardUiState()
        )

    init {
        runRetentionCleanup()
    }

    fun selectFilter(filter: ClipboardFilter) {
        selectedFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectCollectionFilter(collectionId: String?) {
        selectedCollectionId.value = if (selectedCollectionId.value == collectionId) null else collectionId
    }

    fun selectTagFilter(tagId: String?) {
        selectedTagId.value = if (selectedTagId.value == tagId) null else tagId
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedCollectionId.value = null
        selectedTagId.value = null
    }

    fun captureFromSystemClipboard(text: String) {
        captureText(
            text = text,
            title = null,
            source = CaptureSource.CLIPBOARD,
            collectionId = null,
            tagNames = emptyList()
        )
    }

    fun captureText(
        text: String,
        title: String?,
        source: CaptureSource,
        collectionId: String?,
        tagNames: List<String>,
        allowDuplicate: Boolean = false
    ) {
        viewModelScope.launch {
            val retentionDays = preferencesRepository.userPreferences.first().clipboardRetentionDays
            when (
                clipboardRepository.captureText(
                    text = text,
                    title = title,
                    source = source,
                    collectionId = collectionId,
                    tagNames = tagNames,
                    retentionDays = retentionDays,
                    allowDuplicate = allowDuplicate
                )
            ) {
                is CaptureResult.Created -> {
                    if (selectedFilter.value == ClipboardFilter.TRASH || selectedFilter.value == ClipboardFilter.ARCHIVED) {
                        selectedFilter.value = ClipboardFilter.ACTIVE
                    }
                    _events.emit(ClipboardUiEvent.ShowMessage("Saved to clipboard history"))
                }
                is CaptureResult.DuplicateUpdated -> {
                    if (selectedFilter.value != ClipboardFilter.ACTIVE) {
                        selectedFilter.value = ClipboardFilter.ACTIVE
                    }
                    _events.emit(ClipboardUiEvent.ShowMessage("Already in history — moved to top"))
                }
                CaptureResult.EmptyInput -> {
                    _events.emit(ClipboardUiEvent.ShowMessage("Enter some text before saving"))
                }
            }
        }
    }

    fun updateEntry(
        id: String,
        title: String,
        textContent: String,
        collectionId: String?,
        tagNames: List<String>
    ) {
        viewModelScope.launch {
            val updated = clipboardRepository.updateEntry(
                id = id,
                title = title,
                textContent = textContent,
                collectionId = collectionId,
                tagNames = tagNames
            )
            if (updated) {
                _events.emit(ClipboardUiEvent.ShowMessage("Clipboard entry updated"))
            } else {
                _events.emit(ClipboardUiEvent.ShowMessage("Text content cannot be empty"))
            }
        }
    }

    fun togglePinned(entry: ClipboardEntry) {
        viewModelScope.launch {
            val retentionDays = preferencesRepository.userPreferences.first().clipboardRetentionDays
            val nextPinned = !entry.item.pinned
            clipboardRepository.setPinned(entry.item.id, nextPinned, retentionDays)
            _events.emit(
                ClipboardUiEvent.ShowMessage(
                    if (nextPinned) "Pinned (exempt from auto-expiration)" else "Unpinned"
                )
            )
        }
    }

    fun toggleFavorite(entry: ClipboardEntry) {
        viewModelScope.launch {
            val nextFavorite = !entry.item.favorite
            clipboardRepository.setFavorite(entry.item.id, nextFavorite)
        }
    }

    fun toggleArchived(entry: ClipboardEntry) {
        viewModelScope.launch {
            val nextArchived = !entry.item.archived
            clipboardRepository.setArchived(entry.item.id, nextArchived)
            _events.emit(
                ClipboardUiEvent.ShowMessage(
                    if (nextArchived) "Moved to Archive" else "Restored from Archive"
                )
            )
        }
    }

    fun moveToTrash(entry: ClipboardEntry) {
        viewModelScope.launch {
            clipboardRepository.moveToTrash(entry.item.id)
            _events.emit(
                ClipboardUiEvent.ShowMessage(
                    message = "Moved to Trash",
                    undoTrashItemId = entry.item.id
                )
            )
        }
    }

    fun restoreFromTrash(id: String) {
        viewModelScope.launch {
            clipboardRepository.restoreFromTrash(id)
            _events.emit(ClipboardUiEvent.ShowMessage("Restored from Trash"))
        }
    }

    fun deletePermanently(id: String) {
        viewModelScope.launch {
            clipboardRepository.deletePermanently(id)
            _events.emit(ClipboardUiEvent.ShowMessage("Deleted permanently"))
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            val removed = clipboardRepository.emptyTrash()
            _events.emit(
                ClipboardUiEvent.ShowMessage(
                    if (removed > 0) "Cleared $removed items from Trash" else "Trash is already empty"
                )
            )
        }
    }

    fun markCopied(entry: ClipboardEntry) {
        viewModelScope.launch {
            clipboardRepository.markAccessed(entry.item.id)
            _events.emit(ClipboardUiEvent.ShowMessage("Copied to clipboard"))
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(ClipboardUiEvent.ShowMessage(message))
        }
    }

    fun createCollection(name: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val created = clipboardRepository.createCollection(name)
            onCreated(created.id)
        }
    }

    fun runRetentionCleanup() {
        viewModelScope.launch {
            val retentionDays = preferencesRepository.userPreferences.first().clipboardRetentionDays
            clipboardRepository.applyRetentionPolicy(retentionDays)
        }
    }

    class Factory(
        private val clipboardRepository: ClipboardRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClipboardViewModel(clipboardRepository, preferencesRepository) as T
        }
    }
}
