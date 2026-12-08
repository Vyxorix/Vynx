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
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import com.vyxorix.vynx.domain.tools.RegexFlags
import com.vyxorix.vynx.domain.tools.RegexTestResult
import com.vyxorix.vynx.domain.tools.TextMetrics
import com.vyxorix.vynx.domain.tools.TextToolkitEngine
import com.vyxorix.vynx.domain.tools.ToolCategory
import com.vyxorix.vynx.domain.tools.ToolkitResult
import com.vyxorix.vynx.domain.tools.ToolkitTool
import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ToolsUiState(
    val selectedCategory: ToolCategory? = null,
    val selectedTool: ToolkitTool? = null,
    val inputText: String = "",
    val outputText: String = "",
    val statusSummary: String? = null,
    val errorMessage: String? = null,
    val isProcessing: Boolean = false,
    val whitespaceMode: WhitespaceCleanMode = WhitespaceCleanMode.STANDARD,
    val sha256Uppercase: Boolean = false,
    val textMetrics: TextMetrics = TextMetrics(),
    val regexPattern: String = "",
    val regexFlags: RegexFlags = RegexFlags(),
    val regexResult: RegexTestResult? = null,
    val collections: List<WorkspaceCollection> = emptyList()
)

sealed interface ToolsUiEvent {
    data class ShowMessage(val message: String) : ToolsUiEvent
}

/**
 * ViewModel for VYNX's offline Text Toolkit.
 * Input text is preserved until the user explicitly applies a result or clears it.
 */
class ToolsViewModel(
    private val organizationRepository: WorkspaceOrganizationRepository,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _state = MutableStateFlow(ToolsUiState())
    private val _events = MutableSharedFlow<ToolsUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ToolsUiEvent> = _events.asSharedFlow()

    private var transformJob: Job? = null
    private var counterJob: Job? = null
    private var regexJob: Job? = null

    val uiState: StateFlow<ToolsUiState> = combine(
        _state,
        organizationRepository.observeCollectionSummaries()
    ) { state, summaries ->
        state.copy(collections = summaries.map { it.collection })
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ToolsUiState()
    )

    fun selectCategory(category: ToolCategory?) {
        _state.update { it.copy(selectedCategory = category) }
    }

    fun selectTool(tool: ToolkitTool?) {
        transformJob?.cancel()
        regexJob?.cancel()
        _state.update {
            it.copy(
                selectedTool = tool,
                outputText = "",
                statusSummary = null,
                errorMessage = null,
                isProcessing = false
            )
        }
        val current = _state.value
        if (tool == ToolkitTool.COUNTER) {
            recomputeMetrics(current.inputText)
        } else if (tool == ToolkitTool.REGEX && current.regexPattern.isNotEmpty()) {
            evaluateRegex()
        }
    }

    fun updateInputText(value: String) {
        _state.update { it.copy(inputText = value, errorMessage = null) }
        when (_state.value.selectedTool) {
            ToolkitTool.COUNTER -> recomputeMetrics(value)
            ToolkitTool.REGEX -> if (_state.value.regexPattern.isNotEmpty()) evaluateRegex()
            else -> Unit
        }
    }

    fun clearInputs() {
        transformJob?.cancel()
        regexJob?.cancel()
        counterJob?.cancel()
        _state.update {
            it.copy(
                inputText = "",
                outputText = "",
                statusSummary = null,
                errorMessage = null,
                isProcessing = false,
                textMetrics = TextMetrics(),
                regexPattern = "",
                regexResult = null
            )
        }
    }

    fun applyOutputToInput() {
        val output = _state.value.outputText
        if (output.isEmpty()) return
        _state.update {
            it.copy(
                inputText = output,
                outputText = "",
                statusSummary = "Applied result to input",
                errorMessage = null
            )
        }
        if (_state.value.selectedTool == ToolkitTool.COUNTER) {
            recomputeMetrics(output)
        } else if (_state.value.selectedTool == ToolkitTool.REGEX && _state.value.regexPattern.isNotEmpty()) {
            evaluateRegex()
        }
    }

    fun formatJson() = runTransform { input -> TextToolkitEngine.formatJson(input) }

    fun minifyJson() = runTransform { input -> TextToolkitEngine.minifyJson(input) }

    fun validateJson() = runTransform { input -> TextToolkitEngine.validateJson(input) }

    fun convertUpperCase() = runTransform { input -> TextToolkitEngine.toUpperCase(input) }

    fun convertLowerCase() = runTransform { input -> TextToolkitEngine.toLowerCase(input) }

    fun convertTitleCase() = runTransform { input -> TextToolkitEngine.toTitleCase(input) }

    fun selectWhitespaceMode(mode: WhitespaceCleanMode) {
        _state.update { it.copy(whitespaceMode = mode) }
    }

    fun cleanWhitespace() {
        val mode = _state.value.whitespaceMode
        runTransform { input -> TextToolkitEngine.cleanWhitespace(input, mode) }
    }

    fun urlEncode() = runTransform { input -> TextToolkitEngine.urlEncode(input) }

    fun urlDecode() = runTransform { input -> TextToolkitEngine.urlDecode(input) }

    fun base64Encode() = runTransform { input -> TextToolkitEngine.base64Encode(input) }

    fun base64Decode() = runTransform { input -> TextToolkitEngine.base64Decode(input) }

    fun toggleSha256Uppercase() {
        val nextUppercase = !_state.value.sha256Uppercase
        _state.update { it.copy(sha256Uppercase = nextUppercase) }
        if (_state.value.outputText.isNotEmpty() || _state.value.inputText.isNotEmpty()) {
            computeSha256()
        }
    }

    fun computeSha256() {
        val upper = _state.value.sha256Uppercase
        runTransform { input -> TextToolkitEngine.sha256Hex(input, uppercase = upper) }
    }

    fun updateRegexPattern(pattern: String) {
        _state.update { it.copy(regexPattern = pattern) }
        if (pattern.isEmpty()) {
            regexJob?.cancel()
            _state.update { it.copy(regexResult = null, errorMessage = null) }
        } else {
            evaluateRegex()
        }
    }

    fun toggleRegexIgnoreCase() {
        _state.update { it.copy(regexFlags = it.regexFlags.copy(ignoreCase = !it.regexFlags.ignoreCase)) }
        if (_state.value.regexPattern.isNotEmpty()) evaluateRegex()
    }

    fun toggleRegexMultiline() {
        _state.update { it.copy(regexFlags = it.regexFlags.copy(multiline = !it.regexFlags.multiline)) }
        if (_state.value.regexPattern.isNotEmpty()) evaluateRegex()
    }

    fun toggleRegexDotMatchesAll() {
        _state.update {
            it.copy(regexFlags = it.regexFlags.copy(dotMatchesAll = !it.regexFlags.dotMatchesAll))
        }
        if (_state.value.regexPattern.isNotEmpty()) evaluateRegex()
    }

    fun evaluateRegex() {
        regexJob?.cancel()
        val pattern = _state.value.regexPattern
        val input = _state.value.inputText
        val flags = _state.value.regexFlags
        regexJob = viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = withContext(dispatchers.default) {
                TextToolkitEngine.testRegex(pattern = pattern, input = input, flags = flags)
            }
            _state.update {
                it.copy(
                    isProcessing = false,
                    regexResult = result,
                    errorMessage = (result as? RegexTestResult.Invalid)?.errorMessage
                )
            }
        }
    }

    fun defaultSavePayload(): SaveResultDefaults? {
        val current = _state.value
        val tool = current.selectedTool ?: return null
        return when (tool) {
            ToolkitTool.MARKDOWN -> {
                if (current.inputText.isBlank()) null
                else SaveResultDefaults(
                    suggestedTitle = "Markdown Note",
                    content = current.inputText,
                    contentType = ContentType.MARKDOWN,
                    contentFormat = NoteFormat.MARKDOWN,
                    languageLabel = null
                )
            }
            ToolkitTool.COUNTER -> {
                val m = current.textMetrics
                val summary = buildString {
                    appendLine("Characters (with spaces): ${m.charactersWithSpaces}")
                    appendLine("Characters (without spaces): ${m.charactersWithoutSpaces}")
                    appendLine("Words: ${m.words}")
                    appendLine("Lines: ${m.lines}")
                    appendLine("Sentences: ${m.sentences}")
                    append("UTF-8 bytes: ${m.utf8Bytes}")
                }
                SaveResultDefaults(
                    suggestedTitle = "Word Count Summary",
                    content = summary,
                    contentType = ContentType.NOTE,
                    contentFormat = NoteFormat.PLAIN,
                    languageLabel = null
                )
            }
            ToolkitTool.JSON -> {
                val text = current.outputText.ifBlank { current.inputText }
                if (text.isBlank()) null
                else SaveResultDefaults(
                    suggestedTitle = "Formatted JSON",
                    content = text,
                    contentType = ContentType.CODE_SNIPPET,
                    contentFormat = NoteFormat.PLAIN,
                    languageLabel = "JSON"
                )
            }
            ToolkitTool.REGEX -> {
                val res = current.regexResult as? RegexTestResult.Valid ?: return null
                val body = buildString {
                    appendLine("Pattern: ${current.regexPattern}")
                    appendLine("Matches: ${res.totalMatches}")
                    res.matches.forEach { detail ->
                        appendLine("#${detail.index} [${detail.start}..${detail.end}]: ${detail.matchedText}")
                    }
                }.trimEnd()
                SaveResultDefaults(
                    suggestedTitle = "Regex Matches",
                    content = body,
                    contentType = ContentType.NOTE,
                    contentFormat = NoteFormat.PLAIN,
                    languageLabel = null
                )
            }
            else -> {
                val text = current.outputText
                if (text.isBlank()) null
                else SaveResultDefaults(
                    suggestedTitle = tool.title,
                    content = text,
                    contentType = ContentType.NOTE,
                    contentFormat = NoteFormat.PLAIN,
                    languageLabel = null
                )
            }
        }
    }

    fun saveResultToWorkspace(
        title: String,
        content: String,
        contentType: ContentType,
        contentFormat: NoteFormat,
        languageLabel: String?,
        collectionId: String?,
        tagNames: List<String>
    ) {
        viewModelScope.launch {
            runCatching {
                organizationRepository.saveNoteOrSnippet(
                    id = null,
                    title = title,
                    content = content,
                    contentType = contentType,
                    contentFormat = contentFormat,
                    languageLabel = languageLabel,
                    collectionId = collectionId,
                    tagNames = tagNames
                )
            }.onSuccess {
                _events.emit(ToolsUiEvent.ShowMessage("Saved to workspace"))
            }.onFailure { error ->
                _events.emit(ToolsUiEvent.ShowMessage(error.message ?: "Unable to save result"))
            }
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(ToolsUiEvent.ShowMessage(message))
        }
    }

    private fun runTransform(transform: (String) -> ToolkitResult) {
        transformJob?.cancel()
        val inputSnapshot = _state.value.inputText
        transformJob = viewModelScope.launch {
            _state.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = withContext(dispatchers.default) {
                transform(inputSnapshot)
            }
            when (result) {
                is ToolkitResult.Success -> _state.update {
                    it.copy(
                        isProcessing = false,
                        outputText = result.output,
                        statusSummary = result.summary,
                        errorMessage = null
                    )
                }
                is ToolkitResult.Failure -> _state.update {
                    it.copy(
                        isProcessing = false,
                        statusSummary = null,
                        errorMessage = result.errorMessage
                    )
                }
            }
        }
    }

    private fun recomputeMetrics(input: String) {
        counterJob?.cancel()
        counterJob = viewModelScope.launch {
            val metrics = withContext(dispatchers.default) {
                TextToolkitEngine.countTextMetrics(input)
            }
            _state.update { it.copy(textMetrics = metrics) }
        }
    }

    data class SaveResultDefaults(
        val suggestedTitle: String,
        val content: String,
        val contentType: ContentType,
        val contentFormat: NoteFormat,
        val languageLabel: String?
    )

    class Factory(
        private val organizationRepository: WorkspaceOrganizationRepository,
        private val dispatchers: DispatcherProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolsViewModel(organizationRepository, dispatchers) as T
        }
    }
}
