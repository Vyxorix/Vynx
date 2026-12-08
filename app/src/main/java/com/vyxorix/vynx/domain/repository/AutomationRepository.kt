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

import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.workflows.WorkflowExecutionResult
import com.vyxorix.vynx.domain.workflows.WorkflowStep
import com.vyxorix.vynx.domain.workflows.WorkflowValidationResult
import kotlinx.coroutines.flow.Flow

/**
 * Repository managing reusable Templates and ordered local Workflows.
 */
interface AutomationRepository {

    fun observeTemplates(): Flow<List<WorkspaceTemplate>>

    fun observeWorkflows(): Flow<List<WorkspaceWorkflow>>

    suspend fun saveTemplate(
        id: String?,
        name: String,
        content: String,
        category: String,
        pinned: Boolean,
        favorite: Boolean
    ): WorkspaceTemplate

    suspend fun toggleTemplatePinned(id: String, pinned: Boolean)

    suspend fun deleteTemplate(id: String)

    suspend fun saveWorkflow(
        id: String?,
        name: String,
        description: String,
        steps: List<WorkflowStep>,
        pinned: Boolean
    ): WorkspaceWorkflow

    suspend fun toggleWorkflowPinned(id: String, pinned: Boolean)

    suspend fun deleteWorkflow(id: String)

    fun validateWorkflow(steps: List<WorkflowStep>): WorkflowValidationResult

    suspend fun executeWorkflow(input: String, steps: List<WorkflowStep>): WorkflowExecutionResult
}
