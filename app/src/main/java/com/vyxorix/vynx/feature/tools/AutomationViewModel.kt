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

package com.vyxorix.vynx.feature.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.TemplateCategories
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.repository.AutomationRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import com.vyxorix.vynx.domain.workflows.WorkflowExecutionResult
import com.vyxorix.vynx.domain.workflows.WorkflowStep
import com.vyxorix.vynx.domain.workflows.WorkflowValidationResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AutomationUiState(
    val selectedCategory: String? = null,
    val templates: List<WorkspaceTemplate> = emptyList(),
    val filteredTemplates: List<WorkspaceTemplate> = emptyList(),
    val availableCategories: List<String> = TemplateCategories.defaults,
    val workflows: List<WorkspaceWorkflow> = emptyList(),
    val collections: List<WorkspaceCollection> = emptyList(),
    val isRunningWorkflow: Boolean = false,
    val lastExecutionResult: WorkflowExecutionResult? = null
)

sealed interface AutomationUiEvent {
    data class ShowMessage(val message: String) : AutomationUiEvent
}

/**
 * ViewModel managing reusable Templates and deterministic Workflows.
 */
class AutomationViewModel(
    private val automationRepository: AutomationRepository,
    private val organizationRepository: WorkspaceOrganizationRepository
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<String?>(null)
    private val workflowRunState = MutableStateFlow<Pair<Boolean, WorkflowExecutionResult?>>(false to null)

    private val _events = MutableSharedFlow<AutomationUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AutomationUiEvent> = _events.asSharedFlow()

    val uiState: StateFlow<AutomationUiState> = combine(
        selectedCategory,
        automationRepository.observeTemplates(),
        automationRepository.observeWorkflows(),
        organizationRepository.observeCollectionSummaries(),
        workflowRunState
    ) { categoryFilter, templates, workflows, collectionSummaries, runState ->
        val categories = (TemplateCategories.defaults + templates.map { it.category })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val filtered = if (categoryFilter == null) {
            templates
        } else {
            templates.filter { it.category.equals(categoryFilter, ignoreCase = true) }
        }
        AutomationUiState(
            selectedCategory = categoryFilter,
            templates = templates,
            filteredTemplates = filtered,
            availableCategories = categories,
            workflows = workflows,
            collections = collectionSummaries.map { it.collection },
            isRunningWorkflow = runState.first,
            lastExecutionResult = runState.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AutomationUiState()
    )

    fun selectCategory(category: String?) {
        selectedCategory.value = category
    }

    fun saveTemplate(
        id: String?,
        name: String,
        content: String,
        category: String,
        pinned: Boolean,
        favorite: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                automationRepository.saveTemplate(
                    id = id,
                    name = name,
                    content = content,
                    category = category,
                    pinned = pinned,
                    favorite = favorite
                )
            }.onSuccess { saved ->
                _events.emit(AutomationUiEvent.ShowMessage("Saved template \"${saved.name}\""))
            }.onFailure { error ->
                _events.emit(AutomationUiEvent.ShowMessage(error.message ?: "Unable to save template"))
            }
        }
    }

    fun toggleTemplatePinned(template: WorkspaceTemplate) {
        viewModelScope.launch {
            automationRepository.toggleTemplatePinned(template.id, !template.pinned)
        }
    }

    fun deleteTemplate(id: String) {
        viewModelScope.launch {
            automationRepository.deleteTemplate(id)
            _events.emit(AutomationUiEvent.ShowMessage("Template deleted"))
        }
    }

    fun validateWorkflow(steps: List<WorkflowStep>): WorkflowValidationResult =
        automationRepository.validateWorkflow(steps)

    fun saveWorkflow(
        id: String?,
        name: String,
        description: String,
        steps: List<WorkflowStep>,
        pinned: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                automationRepository.saveWorkflow(
                    id = id,
                    name = name,
                    description = description,
                    steps = steps,
                    pinned = pinned
                )
            }.onSuccess { saved ->
                _events.emit(AutomationUiEvent.ShowMessage("Saved workflow \"${saved.name}\""))
            }.onFailure { error ->
                _events.emit(AutomationUiEvent.ShowMessage(error.message ?: "Invalid workflow"))
            }
        }
    }

    fun deleteWorkflow(id: String) {
        viewModelScope.launch {
            automationRepository.deleteWorkflow(id)
            _events.emit(AutomationUiEvent.ShowMessage("Workflow deleted"))
        }
    }

    fun clearExecutionResult() {
        workflowRunState.value = false to null
    }

    fun executeWorkflow(input: String, steps: List<WorkflowStep>) {
        viewModelScope.launch {
            workflowRunState.value = true to workflowRunState.value.second
            val result = automationRepository.executeWorkflow(input = input, steps = steps)
            workflowRunState.value = false to result
        }
    }

    fun saveGeneratedTextToWorkspace(
        title: String,
        content: String,
        collectionId: String? = null
    ) {
        viewModelScope.launch {
            runCatching {
                organizationRepository.saveNoteOrSnippet(
                    id = null,
                    title = title,
                    content = content,
                    contentType = ContentType.NOTE,
                    contentFormat = NoteFormat.PLAIN,
                    languageLabel = null,
                    collectionId = collectionId,
                    tagNames = emptyList()
                )
            }.onSuccess {
                _events.emit(AutomationUiEvent.ShowMessage("Saved generated content to workspace"))
            }.onFailure { error ->
                _events.emit(AutomationUiEvent.ShowMessage(error.message ?: "Unable to save note"))
            }
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(AutomationUiEvent.ShowMessage(message))
        }
    }

    class Factory(
        private val automationRepository: AutomationRepository,
        private val organizationRepository: WorkspaceOrganizationRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AutomationViewModel(automationRepository, organizationRepository) as T
        }
    }
}
