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
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import com.vyxorix.vynx.domain.workflows.TextCaseTarget
import com.vyxorix.vynx.domain.workflows.WorkflowExecutionResult
import com.vyxorix.vynx.domain.workflows.WorkflowStep
import com.vyxorix.vynx.domain.workflows.WorkflowValidationResult

@Composable
fun WorkflowsSection(
    state: AutomationUiState,
    onCreateWorkflow: () -> Unit,
    onRunWorkflow: (WorkspaceWorkflow) -> Unit,
    onEditWorkflow: (WorkspaceWorkflow) -> Unit,
    onDeleteWorkflow: (WorkspaceWorkflow) -> Unit,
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
                text = "Text Workflows",
                style = MaterialTheme.typography.titleMedium
            )
            Button(onClick = onCreateWorkflow) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Workflow")
            }
        }

        if (state.workflows.isEmpty()) {
            VynxEmptyState(
                icon = VynxIcons.AccountTree,
                title = "No workflows yet",
                description = "Chain deterministic text steps like Trim, Find & Replace, Case Conversion, JSON Format, Base64, or SHA-256.",
                primaryActionLabel = "New Workflow",
                onPrimaryAction = onCreateWorkflow,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = state.workflows,
                    key = { it.id },
                    contentType = { "workflow_card" }
                ) { workflow ->
                    WorkflowCard(
                        workflow = workflow,
                        onRun = { onRunWorkflow(workflow) },
                        onEdit = { onEditWorkflow(workflow) },
                        onDelete = { onDeleteWorkflow(workflow) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkflowCard(
    workflow: WorkspaceWorkflow,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    VynxCard(onClick = onRun) {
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
                        text = workflow.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (workflow.description.isNotBlank()) {
                        Text(
                            text = workflow.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onRun) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = "Run workflow",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit workflow",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = VynxIcons.DeleteOutline,
                        contentDescription = "Delete workflow",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                workflow.steps.forEachIndexed { index, step ->
                    VynxTagChip(label = "${index + 1}. ${step.title}")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowEditorSheet(
    existing: WorkspaceWorkflow?,
    validateSteps: (List<WorkflowStep>) -> WorkflowValidationResult,
    onSave: (id: String?, name: String, description: String, steps: List<WorkflowStep>, pinned: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var pinned by remember(existing) { mutableStateOf(existing?.pinned ?: false) }
    val steps = remember(existing) {
        mutableStateListOf<WorkflowStep>().apply {
            if (existing != null) addAll(existing.steps)
        }
    }
    var addStepMenuOpen by remember { mutableStateOf(false) }

    val validation = validateSteps(steps.toList())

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
                text = if (existing == null) "New workflow" else "Edit workflow",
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
                    label = { Text("Workflow name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ordered steps (${steps.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Box {
                        OutlinedButton(onClick = { addStepMenuOpen = true }) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add step")
                        }
                        DropdownMenu(
                            expanded = addStepMenuOpen,
                            onDismissRequest = { addStepMenuOpen = false }
                        ) {
                            val stepPresets: List<Pair<String, WorkflowStep>> = listOf(
                                "Trim & clean whitespace" to WorkflowStep.TrimWhitespace(),
                                "Find & replace text" to WorkflowStep.ReplaceText(),
                                "Change text case" to WorkflowStep.ChangeCase(TextCaseTarget.UPPER),
                                "Format JSON" to WorkflowStep.FormatJson,
                                "Minify JSON" to WorkflowStep.MinifyJson,
                                "URL encode / decode" to WorkflowStep.UrlCodec(encode = true),
                                "Base64 encode / decode" to WorkflowStep.Base64Codec(encode = true),
                                "Add prefix / suffix" to WorkflowStep.AddPrefixSuffix(prefix = "> "),
                                "Sort lines" to WorkflowStep.SortLines(),
                                "SHA-256 hash" to WorkflowStep.ComputeSha256()
                            )
                            stepPresets.forEach { (label, preset) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        steps.add(preset)
                                        addStepMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                steps.forEachIndexed { index, step ->
                    EditableStepCard(
                        index = index,
                        step = step,
                        canMoveUp = index > 0,
                        canMoveDown = index < steps.lastIndex,
                        onUpdate = { updated -> steps[index] = updated },
                        onMoveUp = {
                            val prev = steps[index - 1]
                            steps[index - 1] = step
                            steps[index] = prev
                        },
                        onMoveDown = {
                            val next = steps[index + 1]
                            steps[index + 1] = step
                            steps[index] = next
                        },
                        onRemove = { steps.removeAt(index) }
                    )
                }

                if (validation is WorkflowValidationResult.Invalid) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validation.errors.joinToString("\n") { it.message },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text("Pin workflow")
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
                            description,
                            steps.toList(),
                            pinned
                        )
                    },
                    enabled = validation is WorkflowValidationResult.Valid,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditableStepCard(
    index: Int,
    step: WorkflowStep,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdate: (WorkflowStep) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    VynxCard {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${index + 1}. ${step.title}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (canMoveUp) {
                    IconButton(onClick = onMoveUp) {
                        Icon(VynxIcons.ArrowUpward, contentDescription = "Move step up", modifier = Modifier.size(18.dp))
                    }
                }
                if (canMoveDown) {
                    IconButton(onClick = onMoveDown) {
                        Icon(VynxIcons.ArrowDownward, contentDescription = "Move step down", modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove step", modifier = Modifier.size(18.dp))
                }
            }

            when (step) {
                is WorkflowStep.TrimWhitespace -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WhitespaceCleanMode.entries.forEach { mode ->
                            FilterChip(
                                selected = step.mode == mode,
                                onClick = { onUpdate(step.copy(mode = mode)) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }

                is WorkflowStep.ReplaceText -> {
                    OutlinedTextField(
                        value = step.find,
                        onValueChange = { onUpdate(step.copy(find = it)) },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = step.replaceWith,
                        onValueChange = { onUpdate(step.copy(replaceWith = it)) },
                        label = { Text("Replace with") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = step.ignoreCase,
                            onClick = { onUpdate(step.copy(ignoreCase = !step.ignoreCase)) },
                            label = { Text("Ignore case") }
                        )
                        FilterChip(
                            selected = step.useRegex,
                            onClick = { onUpdate(step.copy(useRegex = !step.useRegex)) },
                            label = { Text("Use regex") }
                        )
                    }
                }

                is WorkflowStep.ChangeCase -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextCaseTarget.entries.forEach { target ->
                            FilterChip(
                                selected = step.targetCase == target,
                                onClick = { onUpdate(step.copy(targetCase = target)) },
                                label = { Text(target.label) }
                            )
                        }
                    }
                }

                is WorkflowStep.UrlCodec -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = step.encode,
                            onClick = { onUpdate(step.copy(encode = true)) },
                            label = { Text("Encode") }
                        )
                        FilterChip(
                            selected = !step.encode,
                            onClick = { onUpdate(step.copy(encode = false)) },
                            label = { Text("Decode") }
                        )
                    }
                }

                is WorkflowStep.Base64Codec -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = step.encode,
                            onClick = { onUpdate(step.copy(encode = true)) },
                            label = { Text("Encode") }
                        )
                        FilterChip(
                            selected = !step.encode,
                            onClick = { onUpdate(step.copy(encode = false)) },
                            label = { Text("Decode") }
                        )
                    }
                }

                is WorkflowStep.AddPrefixSuffix -> {
                    OutlinedTextField(
                        value = step.prefix,
                        onValueChange = { onUpdate(step.copy(prefix = it)) },
                        label = { Text("Prefix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = step.suffix,
                        onValueChange = { onUpdate(step.copy(suffix = it)) },
                        label = { Text("Suffix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilterChip(
                        selected = step.perLine,
                        onClick = { onUpdate(step.copy(perLine = !step.perLine)) },
                        label = { Text("Apply per line") }
                    )
                }

                is WorkflowStep.SortLines -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = step.descending,
                            onClick = { onUpdate(step.copy(descending = !step.descending)) },
                            label = { Text("Descending") }
                        )
                        FilterChip(
                            selected = step.removeDuplicates,
                            onClick = { onUpdate(step.copy(removeDuplicates = !step.removeDuplicates)) },
                            label = { Text("Remove duplicates") }
                        )
                    }
                }

                is WorkflowStep.ComputeSha256 -> {
                    FilterChip(
                        selected = step.uppercase,
                        onClick = { onUpdate(step.copy(uppercase = !step.uppercase)) },
                        label = { Text("Uppercase hex") }
                    )
                }

                WorkflowStep.FormatJson, WorkflowStep.MinifyJson -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RunWorkflowSheet(
    workflow: WorkspaceWorkflow,
    isRunning: Boolean,
    executionResult: WorkflowExecutionResult?,
    onPasteFromClipboard: () -> String?,
    onRun: (String) -> Unit,
    onCopyOutput: (String) -> Unit,
    onSaveOutputToWorkspace: (title: String, output: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember(workflow.id) { mutableStateOf("") }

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
                text = workflow.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Input (preserved on failure)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = {
                            onPasteFromClipboard()?.let { pasted ->
                                inputText = pasted
                            }
                        }
                    ) {
                        Icon(VynxIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Paste")
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Enter text to run through ${workflow.steps.size} steps…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onRun(inputText) },
                    enabled = !isRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Workflow")
                }

                when (executionResult) {
                    is WorkflowExecutionResult.Success -> {
                        Text(
                            text = "Execution trace (${executionResult.traces.size} steps)",
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            executionResult.traces.forEach { trace ->
                                VynxTagChip(
                                    label = "#${trace.stepIndex + 1} ${trace.stepTitle} (${trace.inputLength}→${trace.outputLength})"
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = executionResult.output,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is WorkflowExecutionResult.Failure -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${executionResult.errorMessage}\nOriginal input was preserved.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    null -> Unit
                }
            }

            if (executionResult is WorkflowExecutionResult.Success) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { onCopyOutput(executionResult.output) }) {
                        Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                    OutlinedButton(onClick = { inputText = executionResult.output }) {
                        Icon(VynxIcons.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply to input")
                    }
                    OutlinedButton(
                        onClick = { onSaveOutputToWorkspace(workflow.name, executionResult.output) }
                    ) {
                        Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save note")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
