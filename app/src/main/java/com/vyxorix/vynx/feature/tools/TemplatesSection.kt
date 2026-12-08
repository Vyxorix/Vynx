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

import com.vyxorix.vynx.core.ui.VynxIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.templates.MissingVariablePolicy
import com.vyxorix.vynx.domain.templates.TemplateEngine
import com.vyxorix.vynx.domain.templates.TemplateRenderResult

@Composable
fun TemplatesSection(
    state: AutomationUiState,
    onSelectCategory: (String?) -> Unit,
    onCreateTemplate: () -> Unit,
    onApplyTemplate: (WorkspaceTemplate) -> Unit,
    onEditTemplate: (WorkspaceTemplate) -> Unit,
    onTogglePin: (WorkspaceTemplate) -> Unit,
    onDeleteTemplate: (WorkspaceTemplate) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reusable Templates",
                style = MaterialTheme.typography.titleMedium
            )
            Button(onClick = onCreateTemplate) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Template")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "cat_all") {
                FilterChip(
                    selected = state.selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All (${state.templates.size})") }
                )
            }
            items(state.availableCategories, key = { "cat_$it" }) { category ->
                FilterChip(
                    selected = state.selectedCategory.equals(category, ignoreCase = true),
                    onClick = { onSelectCategory(category) },
                    label = { Text(category) }
                )
            }
        }

        if (state.filteredTemplates.isEmpty()) {
            VynxEmptyState(
                icon = VynxIcons.Description,
                title = "No templates yet",
                description = "Create templates with {{variable}} placeholders for repeatable messages, notes, or bug reports.",
                primaryActionLabel = "New Template",
                onPrimaryAction = onCreateTemplate,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = state.filteredTemplates,
                    key = { it.id },
                    contentType = { "template_card" }
                ) { template ->
                    TemplateCard(
                        template = template,
                        onApply = { onApplyTemplate(template) },
                        onEdit = { onEditTemplate(template) },
                        onTogglePin = { onTogglePin(template) },
                        onDelete = { onDeleteTemplate(template) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateCard(
    template: WorkspaceTemplate,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val variables = remember(template.content) { TemplateEngine.extractVariables(template.content) }

    VynxCard(onClick = onApply) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = template.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = VynxIcons.PushPin,
                        contentDescription = if (template.pinned) "Unpin template" else "Pin template",
                        tint = if (template.pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit template",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = VynxIcons.DeleteOutline,
                        contentDescription = "Delete template",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VynxTagChip(label = template.category)
                variables.take(4).forEach { variable ->
                    VynxTagChip(label = "{{$variable}}")
                }
                if (variables.size > 4) {
                    VynxTagChip(label = "+${variables.size - 4} vars")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TemplateEditorSheet(
    existing: WorkspaceTemplate?,
    suggestedCategories: List<String>,
    onSave: (id: String?, name: String, content: String, category: String, pinned: Boolean, favorite: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember(existing) { mutableStateOf(existing?.category ?: "General") }
    var content by remember(existing) { mutableStateOf(existing?.content.orEmpty()) }
    var pinned by remember(existing) { mutableStateOf(existing?.pinned ?: false) }

    val extractedVars = remember(content) { TemplateEngine.extractVariables(content) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "New template" else "Edit template",
                style = MaterialTheme.typography.titleLarge
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestedCategories.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Template body") },
                    placeholder = { Text("Hello {{name}},\nYour request regarding {{topic}} is ready.") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Syntax: {{variable}} for placeholders, \\{{ for literal braces.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (extractedVars.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        extractedVars.forEach { variable ->
                            VynxTagChip(label = "{{$variable}}")
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text("Pin template")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            existing?.id,
                            name,
                            content,
                            category,
                            pinned,
                            existing?.favorite ?: false
                        )
                    },
                    enabled = content.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ApplyTemplateSheet(
    template: WorkspaceTemplate,
    onCopyRendered: (String) -> Unit,
    onSaveRenderedToWorkspace: (title: String, renderedText: String) -> Unit,
    onEditTemplate: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val variables = remember(template.content) { TemplateEngine.extractVariables(template.content) }
    val valuesMap = remember(template.id, template.content) { mutableStateMapOf<String, String>() }
    var missingPolicy by remember { mutableStateOf(MissingVariablePolicy.KEEP_PLACEHOLDER) }

    val renderResult = TemplateEngine.render(
        template = template.content,
        values = valuesMap.toMap(),
        missingPolicy = missingPolicy
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = template.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(onClick = onEditTemplate) {
                    Text("Edit")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (variables.isNotEmpty()) {
                    Text(
                        text = "Variables",
                        style = MaterialTheme.typography.titleMedium
                    )
                    variables.forEach { key ->
                        OutlinedTextField(
                            value = valuesMap[key].orEmpty(),
                            onValueChange = { valuesMap[key] = it },
                            label = { Text(key) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Text(
                    text = "Missing variables",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MissingVariablePolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = missingPolicy == policy,
                            onClick = { missingPolicy = policy },
                            label = { Text(policy.label) }
                        )
                    }
                }

                Text(
                    text = "Preview",
                    style = MaterialTheme.typography.titleMedium
                )
                when (renderResult) {
                    is TemplateRenderResult.Success -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = renderResult.renderedText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    is TemplateRenderResult.MissingVariables -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Fill required variables: ${renderResult.missingKeys.joinToString(", ")}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            val rendered = (renderResult as? TemplateRenderResult.Success)?.renderedText
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { if (rendered != null) onCopyRendered(rendered) },
                    enabled = rendered != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = {
                        if (rendered != null) {
                            onSaveRenderedToWorkspace(template.name, rendered)
                        }
                    },
                    enabled = rendered != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save note")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
