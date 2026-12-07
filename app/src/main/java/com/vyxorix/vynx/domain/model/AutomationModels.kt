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
