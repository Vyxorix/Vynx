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
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxConfirmationDialog
import com.vyxorix.vynx.core.ui.VynxMarkdownPreview
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.tools.RegexFlags
import com.vyxorix.vynx.domain.tools.RegexMatchDetail
import com.vyxorix.vynx.domain.tools.RegexTestResult
import com.vyxorix.vynx.domain.tools.TextMetrics
import com.vyxorix.vynx.domain.tools.ToolCategory
import com.vyxorix.vynx.domain.tools.ToolkitTool
import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.vynx.platform.clipboard.ClipboardReadResult

private enum class ToolsMode(val label: String) {
    UTILITIES("Utilities"),
    TEMPLATES("Templates"),
    WORKFLOWS("Workflows")
}

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    automationViewModel: AutomationViewModel,
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val automationState by automationViewModel.uiState.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(ToolsMode.UTILITIES) }
    var saveDefaults by remember { mutableStateOf<ToolsViewModel.SaveResultDefaults?>(null) }

    var editingTemplate by remember { mutableStateOf<WorkspaceTemplate?>(null) }
    var showTemplateEditor by remember { mutableStateOf(false) }
    var applyingTemplate by remember { mutableStateOf<WorkspaceTemplate?>(null) }
    var deletingTemplateId by remember { mutableStateOf<String?>(null) }

    var editingWorkflow by remember { mutableStateOf<WorkspaceWorkflow?>(null) }
    var showWorkflowEditor by remember { mutableStateOf(false) }
    var runningWorkflow by remember { mutableStateOf<WorkspaceWorkflow?>(null) }
    var deletingWorkflowId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ToolsUiEvent.ShowMessage -> {
                    onShowSnackbar(event.message, null, null)
                }
            }
        }
    }

    LaunchedEffect(automationViewModel) {
        automationViewModel.events.collect { event ->
            when (event) {
                is AutomationUiEvent.ShowMessage -> {
                    onShowSnackbar(event.message, null, null)
                }
            }
        }
    }

    val activeTool = state.selectedTool
    BackHandler(enabled = activeTool != null) {
        viewModel.selectTool(null)
    }

    val pasteFromClipboard: () -> Unit = {
        when (val read = AndroidClipboardHelper.readPrimaryText(context)) {
            is ClipboardReadResult.Success -> viewModel.updateInputText(read.text)
            ClipboardReadResult.Empty -> viewModel.notifyMessage("System clipboard is empty")
            ClipboardReadResult.Unavailable -> viewModel.notifyMessage("Clipboard content unavailable or non-text")
        }
    }

    val readClipboardOnce: () -> String? = {
        when (val read = AndroidClipboardHelper.readPrimaryText(context)) {
            is ClipboardReadResult.Success -> read.text
            ClipboardReadResult.Empty -> {
                automationViewModel.notifyMessage("System clipboard is empty")
                null
            }
            ClipboardReadResult.Unavailable -> {
                automationViewModel.notifyMessage("Clipboard content unavailable or non-text")
                null
            }
        }
    }

    val copyOutput: (String) -> Unit = { value ->
        if (AndroidClipboardHelper.copyText(context, activeTool?.title ?: "Vynx", value)) {
            viewModel.notifyMessage("Copied to clipboard")
        } else {
            viewModel.notifyMessage("Unable to copy to clipboard")
        }
    }

    if (activeTool == null) {
        Column(modifier = modifier.fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ToolsMode.entries, key = { it.name }) { candidate ->
                    FilterChip(
                        selected = mode == candidate,
                        onClick = { mode = candidate },
                        label = { Text(candidate.label) }
                    )
                }
            }

            when (mode) {
                ToolsMode.UTILITIES -> ToolsHubView(
                    state = state,
                    onSelectCategory = viewModel::selectCategory,
                    onSelectTool = viewModel::selectTool,
                    modifier = Modifier.weight(1f)
                )

                ToolsMode.TEMPLATES -> TemplatesSection(
                    state = automationState,
                    onSelectCategory = automationViewModel::selectCategory,
                    onCreateTemplate = {
                        editingTemplate = null
                        showTemplateEditor = true
                    },
                    onApplyTemplate = { applyingTemplate = it },
                    onEditTemplate = {
                        editingTemplate = it
                        showTemplateEditor = true
                    },
                    onTogglePin = automationViewModel::toggleTemplatePinned,
                    onDeleteTemplate = { deletingTemplateId = it.id },
                    modifier = Modifier.weight(1f)
                )

                ToolsMode.WORKFLOWS -> WorkflowsSection(
                    state = automationState,
                    onCreateWorkflow = {
                        editingWorkflow = null
                        showWorkflowEditor = true
                    },
                    onRunWorkflow = { wf ->
                        automationViewModel.clearExecutionResult()
                        runningWorkflow = wf
                    },
                    onEditWorkflow = {
                        editingWorkflow = it
                        showWorkflowEditor = true
                    },
                    onDeleteWorkflow = { deletingWorkflowId = it.id },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        ToolDetailWorkspace(
            tool = activeTool,
            state = state,
            viewModel = viewModel,
            onBack = { viewModel.selectTool(null) },
            onPasteInput = pasteFromClipboard,
            onCopyOutput = copyOutput,
            onOpenSaveSheet = {
                val defaults = viewModel.defaultSavePayload()
                if (defaults != null) {
                    saveDefaults = defaults
                } else {
                    viewModel.notifyMessage("Run a transformation or enter content before saving")
                }
            },
            modifier = modifier
        )
    }

    val pendingSave = saveDefaults
    if (pendingSave != null) {
        SaveToolkitResultSheet(
            defaults = pendingSave,
            collections = state.collections,
            onSave = { title, collectionId, tags ->
                viewModel.saveResultToWorkspace(
                    title = title,
                    content = pendingSave.content,
                    contentType = pendingSave.contentType,
                    contentFormat = pendingSave.contentFormat,
                    languageLabel = pendingSave.languageLabel,
                    collectionId = collectionId,
                    tagNames = tags
                )
                saveDefaults = null
            },
            onDismiss = { saveDefaults = null }
        )
    }

    if (showTemplateEditor) {
        TemplateEditorSheet(
            existing = editingTemplate,
            suggestedCategories = automationState.availableCategories,
            onSave = { id, name, content, category, pinned, favorite ->
                automationViewModel.saveTemplate(id, name, content, category, pinned, favorite)
                showTemplateEditor = false
            },
            onDismiss = { showTemplateEditor = false }
        )
    }

    val activeApplyTemplate = applyingTemplate
    if (activeApplyTemplate != null) {
        ApplyTemplateSheet(
            template = activeApplyTemplate,
            onCopyRendered = { rendered ->
                copyOutput(rendered)
                applyingTemplate = null
            },
            onSaveRenderedToWorkspace = { title, rendered ->
                automationViewModel.saveGeneratedTextToWorkspace(title = title, content = rendered)
                applyingTemplate = null
            },
            onEditTemplate = {
                editingTemplate = activeApplyTemplate
                applyingTemplate = null
                showTemplateEditor = true
            },
            onDismiss = { applyingTemplate = null }
        )
    }

    if (deletingTemplateId != null) {
        val targetId = deletingTemplateId!!
        VynxConfirmationDialog(
            title = "Delete template?",
            message = "This reusable template will be removed permanently.",
            confirmLabel = "Delete",
            onConfirm = {
                deletingTemplateId = null
                automationViewModel.deleteTemplate(targetId)
            },
            onDismiss = { deletingTemplateId = null }
        )
    }

    if (showWorkflowEditor) {
        WorkflowEditorSheet(
            existing = editingWorkflow,
            validateSteps = automationViewModel::validateWorkflow,
            onSave = { id, name, desc, steps, pinned ->
                automationViewModel.saveWorkflow(id, name, desc, steps, pinned)
                showWorkflowEditor = false
            },
            onDismiss = { showWorkflowEditor = false }
        )
    }

    val activeRunWorkflow = runningWorkflow
    if (activeRunWorkflow != null) {
        RunWorkflowSheet(
            workflow = activeRunWorkflow,
            isRunning = automationState.isRunningWorkflow,
            executionResult = automationState.lastExecutionResult,
            onPasteFromClipboard = readClipboardOnce,
            onRun = { input ->
                automationViewModel.executeWorkflow(input = input, steps = activeRunWorkflow.steps)
            },
            onCopyOutput = { output ->
                copyOutput(output)
            },
            onSaveOutputToWorkspace = { title, output ->
                automationViewModel.saveGeneratedTextToWorkspace(title = title, content = output)
                runningWorkflow = null
            },
            onDismiss = {
                runningWorkflow = null
                automationViewModel.clearExecutionResult()
            }
        )
    }

    if (deletingWorkflowId != null) {
        val targetId = deletingWorkflowId!!
        VynxConfirmationDialog(
            title = "Delete workflow?",
            message = "This workflow will be removed permanently.",
            confirmLabel = "Delete",
            onConfirm = {
                deletingWorkflowId = null
                automationViewModel.deleteWorkflow(targetId)
            },
            onDismiss = { deletingWorkflowId = null }
        )
    }
}

@Composable
private fun ToolsHubView(
    state: ToolsUiState,
    onSelectCategory: (ToolCategory?) -> Unit,
    onSelectTool: (ToolkitTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleTools = remember(state.selectedCategory) {
        if (state.selectedCategory == null) {
            ToolkitTool.entries
        } else {
            ToolkitTool.entries.filter { it.category == state.selectedCategory }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tools_hub_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            VynxCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Offline Text Toolkit",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Format JSON, transform text, encode or hash locally, test regex, and preview Markdown without network access.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All (${ToolkitTool.entries.size})") }
                    )
                }
                items(ToolCategory.entries, key = { it.name }, contentType = { "filter_chip" }) { category ->
                    FilterChip(
                        selected = state.selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label) }
                    )
                }
            }
        }

        items(visibleTools, key = { it.name }, contentType = { "tool_card" }) { tool ->
            VynxCard(onClick = { onSelectTool(tool) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = toolIcon(tool),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tool.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    VynxTagChip(label = tool.category.label)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolDetailWorkspace(
    tool: ToolkitTool,
    state: ToolsUiState,
    viewModel: ToolsViewModel,
    onBack: () -> Unit,
    onPasteInput: () -> Unit,
    onCopyOutput: (String) -> Unit,
    onOpenSaveSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Consistent toolkit navigation header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to all tools"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = viewModel::clearInputs) {
                Text("Clear")
            }
        }

        // Quick switcher across tools while keeping input intact
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ToolkitTool.entries, key = { it.name }) { candidate ->
                FilterChip(
                    selected = candidate == tool,
                    onClick = { viewModel.selectTool(candidate) },
                    label = { Text(candidate.shortLabel()) }
                )
            }
        }

        if (state.isProcessing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        val listState = rememberLazyListState()
        LaunchedEffect(state.outputText, state.errorMessage) {
            if ((state.outputText.isNotEmpty() || state.errorMessage != null) &&
                listState.layoutInfo.totalItemsCount > 0
            ) {
                listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .testTag("tools_detail_list"),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tool == ToolkitTool.REGEX) {
                item(key = "regex-pattern") {
                    RegexPatternSection(
                        pattern = state.regexPattern,
                        flags = state.regexFlags,
                        onPatternChange = viewModel::updateRegexPattern,
                        onToggleIgnoreCase = viewModel::toggleRegexIgnoreCase,
                        onToggleMultiline = viewModel::toggleRegexMultiline,
                        onToggleDotMatchesAll = viewModel::toggleRegexDotMatchesAll,
                        onRun = viewModel::evaluateRegex
                    )
                }
            }

            item(key = "input-editor") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (tool == ToolkitTool.REGEX) "Test text" else "Input",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = onPasteInput) {
                            Icon(
                                imageVector = VynxIcons.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste")
                        }
                    }

                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = viewModel::updateInputText,
                        placeholder = { Text(tool.inputPlaceholder()) },
                        minLines = 3,
                        maxLines = 8,
                        textStyle = if (tool == ToolkitTool.JSON || tool == ToolkitTool.BASE64 || tool == ToolkitTool.REGEX) {
                            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item(key = "tool-actions") {
                ToolActionControls(
                    tool = tool,
                    state = state,
                    viewModel = viewModel
                )
            }

            if (state.errorMessage != null) {
                item(key = "error-banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            when (tool) {
                ToolkitTool.COUNTER -> {
                    item(key = "counter-grid") {
                        TextMetricsSection(
                            metrics = state.textMetrics,
                            onCopySummary = {
                                val m = state.textMetrics
                                onCopyOutput(
                                    "Words: ${m.words}, Characters: ${m.charactersWithSpaces} " +
                                        "(no spaces: ${m.charactersWithoutSpaces}), Lines: ${m.lines}, " +
                                        "Sentences: ${m.sentences}, UTF-8 bytes: ${m.utf8Bytes}"
                                )
                            },
                            onSave = onOpenSaveSheet
                        )
                    }
                }

                ToolkitTool.MARKDOWN -> {
                    item(key = "markdown-preview") {
                        MarkdownPreviewSection(
                            markdown = state.inputText,
                            onCopyRaw = { onCopyOutput(state.inputText) },
                            onSave = onOpenSaveSheet
                        )
                    }
                }

                ToolkitTool.REGEX -> {
                    val result = state.regexResult
                    if (result is RegexTestResult.Valid) {
                        item(key = "regex-summary") {
                            RegexMatchesSection(
                                result = result,
                                onCopyMatches = {
                                    onCopyOutput(
                                        result.matches.joinToString("\n") { it.matchedText }
                                    )
                                },
                                onSave = onOpenSaveSheet
                            )
                        }
                    }
                }

                else -> {
                    if (state.outputText.isNotEmpty() || state.statusSummary != null) {
                        item(key = "output-card") {
                            OutputResultSection(
                                outputText = state.outputText,
                                summary = state.statusSummary,
                                monospace = tool == ToolkitTool.JSON ||
                                    tool == ToolkitTool.BASE64 ||
                                    tool == ToolkitTool.URL ||
                                    tool == ToolkitTool.SHA256,
                                onCopy = { onCopyOutput(state.outputText) },
                                onApplyToInput = viewModel::applyOutputToInput,
                                onSave = onOpenSaveSheet
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolActionControls(
    tool: ToolkitTool,
    state: ToolsUiState,
    viewModel: ToolsViewModel
) {
    when (tool) {
        ToolkitTool.JSON -> {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = viewModel::formatJson) { Text("Format JSON") }
                OutlinedButton(onClick = viewModel::minifyJson) { Text("Minify JSON") }
                OutlinedButton(onClick = viewModel::validateJson) { Text("Validate") }
            }
        }

        ToolkitTool.CASE_CONVERTER -> {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = viewModel::convertUpperCase) { Text("UPPERCASE") }
                OutlinedButton(onClick = viewModel::convertLowerCase) { Text("lowercase") }
                OutlinedButton(onClick = viewModel::convertTitleCase) { Text("Title Case") }
            }
        }

        ToolkitTool.WHITESPACE -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WhitespaceCleanMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.whitespaceMode == mode,
                            onClick = { viewModel.selectWhitespaceMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Button(onClick = viewModel::cleanWhitespace) {
                    Text("Clean Whitespace")
                }
            }
        }

        ToolkitTool.URL -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::urlEncode) { Text("URL Encode") }
                OutlinedButton(onClick = viewModel::urlDecode) { Text("URL Decode") }
            }
        }

        ToolkitTool.BASE64 -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::base64Encode) { Text("Encode Base64") }
                OutlinedButton(onClick = viewModel::base64Decode) { Text("Decode Base64") }
            }
        }

        ToolkitTool.SHA256 -> {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = viewModel::computeSha256) { Text("Generate SHA-256") }
                FilterChip(
                    selected = state.sha256Uppercase,
                    onClick = viewModel::toggleSha256Uppercase,
                    label = { Text("Uppercase hex") }
                )
            }
        }

        ToolkitTool.COUNTER, ToolkitTool.REGEX, ToolkitTool.MARKDOWN -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegexPatternSection(
    pattern: String,
    flags: RegexFlags,
    onPatternChange: (String) -> Unit,
    onToggleIgnoreCase: () -> Unit,
    onToggleMultiline: () -> Unit,
    onToggleDotMatchesAll: () -> Unit,
    onRun: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = pattern,
            onValueChange = onPatternChange,
            label = { Text("Regular expression pattern") },
            placeholder = { Text("e.g. \\b([a-zA-Z]+)-(\\d+)\\b") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = flags.ignoreCase,
                onClick = onToggleIgnoreCase,
                label = { Text("Ignore case (i)") }
            )
            FilterChip(
                selected = flags.multiline,
                onClick = onToggleMultiline,
                label = { Text("Multiline (m)") }
            )
            FilterChip(
                selected = flags.dotMatchesAll,
                onClick = onToggleDotMatchesAll,
                label = { Text("Dotall (s)") }
            )
            OutlinedButton(onClick = onRun) {
                Text("Test")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutputResultSection(
    outputText: String,
    summary: String?,
    monospace: Boolean,
    onCopy: () -> Unit,
    onApplyToInput: () -> Unit,
    onSave: () -> Unit
) {
    VynxCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Result",
                    style = MaterialTheme.typography.titleMedium
                )
                if (!summary.isNullOrBlank()) {
                    VynxTagChip(label = summary)
                }
            }

            if (outputText.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = outputText,
                        style = if (monospace) {
                            MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onCopy) {
                        Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                    OutlinedButton(onClick = onApplyToInput) {
                        Icon(VynxIcons.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply to input")
                    }
                    OutlinedButton(onClick = onSave) {
                        Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save result")
                    }
                }
            }
        }
    }
}

@Composable
private fun TextMetricsSection(
    metrics: TextMetrics,
    onCopySummary: () -> Unit,
    onSave: () -> Unit
) {
    VynxCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Live Text Metrics",
                style = MaterialTheme.typography.titleMedium
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Words", metrics.words.toString(), Modifier.weight(1f))
                MetricTile("Characters", metrics.charactersWithSpaces.toString(), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("No spaces", metrics.charactersWithoutSpaces.toString(), Modifier.weight(1f))
                MetricTile("Lines", metrics.lines.toString(), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Sentences", metrics.sentences.toString(), Modifier.weight(1f))
                MetricTile("UTF-8 bytes", metrics.utf8Bytes.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCopySummary) {
                    Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy summary")
                }
                OutlinedButton(onClick = onSave) {
                    Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save result")
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RegexMatchesSection(
    result: RegexTestResult.Valid,
    onCopyMatches: () -> Unit,
    onSave: () -> Unit
) {
    VynxCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (result.totalMatches == 1) "1 match" else "${result.totalMatches} matches",
                    style = MaterialTheme.typography.titleMedium
                )
                if (result.truncated) {
                    VynxTagChip(label = "Showing first ${result.matches.size}")
                }
            }

            if (result.matches.isEmpty()) {
                Text(
                    text = "No matches found in input text.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                result.matches.forEach { detail ->
                    RegexMatchRow(detail)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCopyMatches) {
                        Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy matches")
                    }
                    OutlinedButton(onClick = onSave) {
                        Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save result")
                    }
                }
            }
        }
    }
}

@Composable
private fun RegexMatchRow(detail: RegexMatchDetail) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Match #${detail.index} [${detail.start}..${detail.end}]",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = detail.matchedText.ifEmpty { "<empty match>" },
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            )
            if (detail.groups.isNotEmpty()) {
                Text(
                    text = "Groups: " + detail.groups.mapIndexed { idx, value ->
                        "#${idx + 1}=${value ?: "null"}"
                    }.joinToString(", "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MarkdownPreviewSection(
    markdown: String,
    onCopyRaw: () -> Unit,
    onSave: () -> Unit
) {
    VynxCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Rendered Preview",
                style = MaterialTheme.typography.titleMedium
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                VynxMarkdownPreview(
                    markdown = markdown,
                    modifier = Modifier.padding(12.dp)
                )
            }
            if (markdown.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCopyRaw) {
                        Icon(VynxIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Markdown")
                    }
                    OutlinedButton(onClick = onSave) {
                        Icon(VynxIcons.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save as note")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveToolkitResultSheet(
    defaults: ToolsViewModel.SaveResultDefaults,
    collections: List<WorkspaceCollection>,
    onSave: (title: String, collectionId: String?, tagNames: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(defaults) { mutableStateOf(defaults.suggestedTitle) }
    var selectedCollectionId by remember { mutableStateOf<String?>(null) }
    var tagsInput by remember { mutableStateOf("") }
    var showCollectionMenu by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Save result to workspace",
                style = MaterialTheme.typography.titleLarge
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Box {
                    val colLabel = collections.firstOrNull { it.id == selectedCollectionId }?.name
                        ?: "Unassigned (no collection)"
                    OutlinedButton(
                        onClick = { showCollectionMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(colLabel)
                    }
                    DropdownMenu(
                        expanded = showCollectionMenu,
                        onDismissRequest = { showCollectionMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Unassigned") },
                            onClick = {
                                selectedCollectionId = null
                                showCollectionMenu = false
                            }
                        )
                        collections.forEach { col ->
                            DropdownMenuItem(
                                text = { Text(col.name) },
                                onClick = {
                                    selectedCollectionId = col.id
                                    showCollectionMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text("Tags (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                        val parsedTags = tagsInput.split(',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        onSave(title.ifBlank { defaults.suggestedTitle }, selectedCollectionId, parsedTags)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private fun toolIcon(tool: ToolkitTool): ImageVector = when (tool) {
    ToolkitTool.JSON -> VynxIcons.DataObject
    ToolkitTool.CASE_CONVERTER -> VynxIcons.TextFields
    ToolkitTool.WHITESPACE -> VynxIcons.CleaningServices
    ToolkitTool.COUNTER -> VynxIcons.Numbers
    ToolkitTool.URL -> VynxIcons.Link
    ToolkitTool.BASE64 -> VynxIcons.EnhancedEncryption
    ToolkitTool.SHA256 -> VynxIcons.Fingerprint
    ToolkitTool.REGEX -> VynxIcons.FindInPage
    ToolkitTool.MARKDOWN -> VynxIcons.Article
}

private fun ToolkitTool.shortLabel(): String = when (this) {
    ToolkitTool.JSON -> "JSON"
    ToolkitTool.CASE_CONVERTER -> "Case"
    ToolkitTool.WHITESPACE -> "Whitespace"
    ToolkitTool.COUNTER -> "Counter"
    ToolkitTool.URL -> "URL"
    ToolkitTool.BASE64 -> "Base64"
    ToolkitTool.SHA256 -> "SHA-256"
    ToolkitTool.REGEX -> "Regex"
    ToolkitTool.MARKDOWN -> "Markdown"
}

private fun ToolkitTool.inputPlaceholder(): String = when (this) {
    ToolkitTool.JSON -> "{\"name\":\"Vynx\",\"offline\":true}"
    ToolkitTool.CASE_CONVERTER -> "Enter text to convert case…"
    ToolkitTool.WHITESPACE -> "Paste messy text with extra spaces or blank lines…"
    ToolkitTool.COUNTER -> "Type or paste text to count words and characters…"
    ToolkitTool.URL -> "Enter plain text or %20 URL-encoded text…"
    ToolkitTool.BASE64 -> "Enter UTF-8 text or Base64 string…"
    ToolkitTool.SHA256 -> "Enter text to compute SHA-256 hash…"
    ToolkitTool.REGEX -> "Enter sample text to match against the pattern…"
    ToolkitTool.MARKDOWN -> "# Heading\n\nWrite **Markdown** to preview live…"
}
