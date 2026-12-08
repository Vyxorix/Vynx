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

package com.vyxorix.vynx.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.WorkspaceAttachment
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.repository.ClipboardRepository
import com.vyxorix.vynx.domain.repository.WorkspaceAttachmentRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AutosaveStatus(val label: String) {
    IDLE(""),
    SAVING("Saving…"),
    SAVED("Saved"),
    ERROR("Save failed")
}

data class NoteEditorUiState(
    val isLoading: Boolean = true,
    val itemId: String? = null,
    val title: String = "",
    val content: String = "",
    val contentType: ContentType = ContentType.NOTE,
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    val languageLabel: String = "Kotlin",
    val collectionId: String? = null,
    val tagsInput: String = "",
    val collections: List<WorkspaceCollection> = emptyList(),
    val isPreviewMode: Boolean = false,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val attachments: List<WorkspaceAttachment> = emptyList(),
    val autosaveStatus: AutosaveStatus = AutosaveStatus.IDLE,
    val hasUnsavedChanges: Boolean = false
)

sealed interface NoteEditorEvent {
    data class ShowMessage(val message: String) : NoteEditorEvent
    data object DeletedAndExit : NoteEditorEvent
}

/**
 * ViewModel for Notes and Code Snippets with crash-safe debounced + lifecycle-flushed autosave.
 */
class NoteEditorViewModel(
    private val initialItemId: String?,
    private val initialContentType: ContentType,
    private val initialCollectionId: String?,
    private val organizationRepository: WorkspaceOrganizationRepository,
    private val clipboardRepository: ClipboardRepository,
    private val attachmentRepository: WorkspaceAttachmentRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NoteEditorUiState(
            isLoading = initialItemId != null,
            itemId = initialItemId,
            contentType = initialContentType,
            contentFormat = if (initialContentType == ContentType.CODE_SNIPPET) {
                NoteFormat.CODE
            } else {
                NoteFormat.PLAIN
            },
            collectionId = initialCollectionId
        )
    )
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NoteEditorEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<NoteEditorEvent> = _events.asSharedFlow()

    private var autosaveJob: Job? = null
    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        viewModelScope.launch {
            clipboardRepository.observeCollections().collect { collections ->
                _uiState.update { it.copy(collections = collections) }
            }
        }

        if (initialItemId != null) {
            observeItemAttachments(initialItemId)
            viewModelScope.launch {
                val entry = organizationRepository.getEntryById(initialItemId)
                if (entry != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            itemId = entry.item.id,
                            title = entry.item.title,
                            content = entry.item.textContent,
                            contentType = entry.item.contentType,
                            contentFormat = entry.item.contentFormat,
                            languageLabel = entry.item.languageLabel ?: "Kotlin",
                            collectionId = entry.item.collectionId,
                            tagsInput = entry.tags.joinToString(", ") { tag -> tag.name },
                            pinned = entry.item.pinned,
                            favorite = entry.item.favorite,
                            autosaveStatus = AutosaveStatus.SAVED,
                            hasUnsavedChanges = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.emit(NoteEditorEvent.ShowMessage("Item could not be found"))
                }
            }
        }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title, hasUnsavedChanges = true) }
        scheduleAutosave()
    }

    fun updateContent(content: String) {
        _uiState.update { it.copy(content = content, hasUnsavedChanges = true) }
        scheduleAutosave()
    }

    fun selectFormat(format: NoteFormat) {
        val mappedType = when (format) {
            NoteFormat.CODE -> ContentType.CODE_SNIPPET
            NoteFormat.MARKDOWN -> ContentType.MARKDOWN
            NoteFormat.PLAIN, NoteFormat.RICH_TEXT -> ContentType.NOTE
        }
        _uiState.update {
            it.copy(
                contentFormat = format,
                contentType = mappedType,
                isPreviewMode = if (format == NoteFormat.PLAIN || format == NoteFormat.CODE) false else it.isPreviewMode,
                hasUnsavedChanges = true
            )
        }
        scheduleAutosave()
    }

    fun updateLanguage(language: String) {
        _uiState.update { it.copy(languageLabel = language, hasUnsavedChanges = true) }
        scheduleAutosave()
    }

    fun selectCollection(collectionId: String?) {
        _uiState.update { it.copy(collectionId = collectionId, hasUnsavedChanges = true) }
        scheduleAutosave()
    }

    fun updateTagsInput(tagsInput: String) {
        _uiState.update { it.copy(tagsInput = tagsInput, hasUnsavedChanges = true) }
        scheduleAutosave()
    }

    fun togglePreview() {
        _uiState.update { it.copy(isPreviewMode = !it.isPreviewMode) }
    }

    fun togglePinned() {
        viewModelScope.launch {
            val id = ensureSavedId() ?: return@launch
            val next = !_uiState.value.pinned
            organizationRepository.togglePinned(id, next)
            _uiState.update { it.copy(pinned = next) }
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            val id = ensureSavedId() ?: return@launch
            val next = !_uiState.value.favorite
            organizationRepository.toggleFavorite(id, next)
            _uiState.update { it.copy(favorite = next) }
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            val created = organizationRepository.saveCollection(
                id = null,
                name = name,
                description = "",
                parentId = null,
                colorHex = null,
                iconName = null,
                pinned = false,
                favorite = false
            )
            _uiState.update { it.copy(collectionId = created.id, hasUnsavedChanges = true) }
            scheduleAutosave()
        }
    }

    fun moveToTrash() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            val id = _uiState.value.itemId
            if (id != null) {
                organizationRepository.bulkMoveToTrash(listOf(id))
            }
            _uiState.update { it.copy(hasUnsavedChanges = false) }
            _events.emit(NoteEditorEvent.DeletedAndExit)
        }
    }

    fun flushAutosave() {
        autosaveJob?.cancel()
        val snapshot = _uiState.value
        if (!snapshot.hasUnsavedChanges) return
        if (snapshot.itemId == null && snapshot.title.isBlank() && snapshot.content.isBlank()) return

        fallbackScope.launch {
            persistSnapshot(snapshot)
        }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            val snapshot = _uiState.value
            if (snapshot.itemId == null && snapshot.title.isBlank() && snapshot.content.isBlank()) {
                return@launch
            }
            persistSnapshot(snapshot)
        }
    }

    private suspend fun ensureSavedId(): String? {
        val current = _uiState.value
        if (current.itemId != null) return current.itemId
        if (current.title.isBlank() && current.content.isBlank()) {
            _events.emit(NoteEditorEvent.ShowMessage("Add a title or content first"))
            return null
        }
        return persistSnapshot(current)
    }

    private suspend fun persistSnapshot(snapshot: NoteEditorUiState): String? {
        _uiState.update { it.copy(autosaveStatus = AutosaveStatus.SAVING) }
        return runCatching {
            withContext(NonCancellable) {
                val parsedTags = snapshot.tagsInput
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                organizationRepository.saveNoteOrSnippet(
                    id = snapshot.itemId,
                    title = snapshot.title,
                    content = snapshot.content,
                    contentType = snapshot.contentType,
                    contentFormat = snapshot.contentFormat,
                    languageLabel = snapshot.languageLabel,
                    collectionId = snapshot.collectionId,
                    tagNames = parsedTags
                )
            }
        }.onSuccess { savedId ->
            val previousId = _uiState.value.itemId
            _uiState.update { current ->
                current.copy(
                    itemId = savedId,
                    autosaveStatus = AutosaveStatus.SAVED,
                    hasUnsavedChanges = false
                )
            }
            if (previousId == null) {
                observeItemAttachments(savedId)
            }
        }.onFailure {
            _uiState.update { it.copy(autosaveStatus = AutosaveStatus.ERROR) }
        }.getOrNull()
    }

    private var attachmentsObserveJob: Job? = null

    private fun observeItemAttachments(itemId: String) {
        val repo = attachmentRepository ?: return
        attachmentsObserveJob?.cancel()
        attachmentsObserveJob = viewModelScope.launch {
            repo.observeAttachmentsForItem(itemId).collect { list ->
                _uiState.update { it.copy(attachments = list) }
            }
        }
    }

    fun attachFile(fileName: String, mimeType: String, bytes: ByteArray) {
        val repo = attachmentRepository ?: return
        viewModelScope.launch {
            val existingId = _uiState.value.itemId ?: persistSnapshot(_uiState.value)
            if (existingId == null) {
                _events.emit(NoteEditorEvent.ShowMessage("Save note content before attaching files."))
                return@launch
            }
            observeItemAttachments(existingId)
            runCatching {
                repo.attachBytesToItem(existingId, fileName, mimeType, bytes)
            }.onSuccess { att ->
                _events.emit(NoteEditorEvent.ShowMessage("Attached ${att.originalFileName}"))
            }.onFailure { err ->
                _events.emit(
                    NoteEditorEvent.ShowMessage(err.message ?: "Unable to attach file.")
                )
            }
        }
    }

    fun removeAttachment(attachmentId: String) {
        val repo = attachmentRepository ?: return
        viewModelScope.launch {
            runCatching { repo.removeAttachment(attachmentId) }
                .onFailure { err ->
                    _events.emit(NoteEditorEvent.ShowMessage(err.message ?: "Unable to remove attachment."))
                }
        }
    }

    fun resolveAttachmentFile(attachment: WorkspaceAttachment): File? =
        attachmentRepository?.resolveAttachmentFile(attachment)

    override fun onCleared() {
        flushAutosave()
        super.onCleared()
    }

    companion object {
        private const val AUTOSAVE_DEBOUNCE_MS = 550L
    }

    class Factory(
        private val itemId: String?,
        private val initialContentType: ContentType,
        private val initialCollectionId: String?,
        private val organizationRepository: WorkspaceOrganizationRepository,
        private val clipboardRepository: ClipboardRepository,
        private val attachmentRepository: WorkspaceAttachmentRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NoteEditorViewModel(
                initialItemId = itemId,
                initialContentType = initialContentType,
                initialCollectionId = initialCollectionId,
                organizationRepository = organizationRepository,
                clipboardRepository = clipboardRepository,
                attachmentRepository = attachmentRepository
            ) as T
        }
    }
}
