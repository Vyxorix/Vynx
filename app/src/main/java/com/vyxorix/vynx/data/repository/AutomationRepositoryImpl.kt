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

import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.database.entity.TemplateEntity
import com.vyxorix.vynx.core.database.entity.WorkflowEntity
import com.vyxorix.vynx.data.local.toDomain
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.repository.AutomationRepository
import com.vyxorix.vynx.domain.workflows.WorkflowEngine
import com.vyxorix.vynx.domain.workflows.WorkflowExecutionResult
import com.vyxorix.vynx.domain.workflows.WorkflowStep
import com.vyxorix.vynx.domain.workflows.WorkflowValidationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Room-backed implementation of [AutomationRepository] running workflow execution
 * and JSON step decoding off the main thread.
 */
class AutomationRepositoryImpl(
    database: VynxDatabase,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : AutomationRepository {

    private val automationDao = database.automationDao()

    override fun observeTemplates(): Flow<List<WorkspaceTemplate>> =
        automationDao.observeTemplates()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override fun observeWorkflows(): Flow<List<WorkspaceWorkflow>> =
        automationDao.observeWorkflows()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()

    override suspend fun saveTemplate(
        id: String?,
        name: String,
        content: String,
        category: String,
        pinned: Boolean,
        favorite: Boolean
    ): WorkspaceTemplate {
        val now = timeProvider.nowMillis()
        val existing = id?.let { automationDao.getTemplateById(it) }
        val resolvedId = existing?.id ?: UUID.randomUUID().toString()
        val cleanName = name.trim().ifEmpty { "Untitled Template" }
        val cleanCategory = category.trim().ifEmpty { "General" }

        val entity = TemplateEntity(
            id = resolvedId,
            name = cleanName,
            content = content,
            category = cleanCategory,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            pinned = pinned,
            favorite = favorite
        )
        automationDao.upsertTemplate(entity)
        return entity.toDomain()
    }

    override suspend fun toggleTemplatePinned(id: String, pinned: Boolean) {
        automationDao.updateTemplatePinned(id, pinned, timeProvider.nowMillis())
    }

    override suspend fun deleteTemplate(id: String) {
        automationDao.deleteTemplate(id)
    }

    override suspend fun saveWorkflow(
        id: String?,
        name: String,
        description: String,
        steps: List<WorkflowStep>,
        pinned: Boolean
    ): WorkspaceWorkflow {
        val validation = WorkflowEngine.validate(steps)
        if (validation is WorkflowValidationResult.Invalid) {
            throw IllegalArgumentException(validation.errors.first().message)
        }
        val now = timeProvider.nowMillis()
        val existing = id?.let { automationDao.getWorkflowById(it) }
        val resolvedId = existing?.id ?: UUID.randomUUID().toString()
        val cleanName = name.trim().ifEmpty { "Untitled Workflow" }

        val entity = WorkflowEntity(
            id = resolvedId,
            name = cleanName,
            description = description.trim(),
            serializedSteps = WorkflowEngine.encodeSteps(steps),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            pinned = pinned
        )
        automationDao.upsertWorkflow(entity)
        return entity.toDomain()
    }

    override suspend fun toggleWorkflowPinned(id: String, pinned: Boolean) {
        automationDao.updateWorkflowPinned(id, pinned, timeProvider.nowMillis())
    }

    override suspend fun deleteWorkflow(id: String) {
        automationDao.deleteWorkflow(id)
    }

    override fun validateWorkflow(steps: List<WorkflowStep>): WorkflowValidationResult =
        WorkflowEngine.validate(steps)

    override suspend fun executeWorkflow(
        input: String,
        steps: List<WorkflowStep>
    ): WorkflowExecutionResult = withContext(dispatchers.default) {
        WorkflowEngine.execute(input = input, steps = steps)
    }
}
