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

import com.vyxorix.vynx.domain.workflows.WorkflowStep

/**
 * Built-in template categories suggested in the editor while allowing custom categories.
 */
object TemplateCategories {
    val defaults: List<String> = listOf(
        "General",
        "Email",
        "Code",
        "Meeting",
        "Bug Report"
    )
}

/**
 * Reusable text template containing `{{variable}}` placeholders.
 */
data class WorkspaceTemplate(
    val id: String,
    val name: String,
    val content: String,
    val category: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean
)

/**
 * Persisted ordered sequence of local text transformations.
 */
data class WorkspaceWorkflow(
    val id: String,
    val name: String,
    val description: String,
    val steps: List<WorkflowStep>,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean
)
