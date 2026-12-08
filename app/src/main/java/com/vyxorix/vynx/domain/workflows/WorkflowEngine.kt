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

package com.vyxorix.vynx.domain.workflows

import com.vyxorix.vynx.domain.tools.TextToolkitEngine
import com.vyxorix.vynx.domain.tools.ToolkitResult
import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.regex.PatternSyntaxException

@Serializable
enum class TextCaseTarget(val label: String) {
    UPPER("UPPERCASE"),
    LOWER("lowercase"),
    TITLE("Title Case")
}

@Serializable
sealed interface WorkflowStep {

    val title: String

    @Serializable
    @SerialName("trim_whitespace")
    data class TrimWhitespace(
        val mode: WhitespaceCleanMode = WhitespaceCleanMode.STANDARD
    ) : WorkflowStep {
        override val title: String get() = "Whitespace (${mode.label})"
    }

    @Serializable
    @SerialName("replace_text")
    data class ReplaceText(
        val find: String = "",
        val replaceWith: String = "",
        val ignoreCase: Boolean = false,
        val useRegex: Boolean = false
    ) : WorkflowStep {
        override val title: String
            get() = if (useRegex) "Regex replace" else "Find & replace"
    }

    @Serializable
    @SerialName("change_case")
    data class ChangeCase(
        val targetCase: TextCaseTarget = TextCaseTarget.UPPER
    ) : WorkflowStep {
        override val title: String get() = "Case (${targetCase.label})"
    }

    @Serializable
    @SerialName("format_json")
    data object FormatJson : WorkflowStep {
        override val title: String get() = "Format JSON"
    }

    @Serializable
    @SerialName("minify_json")
    data object MinifyJson : WorkflowStep {
        override val title: String get() = "Minify JSON"
    }

    @Serializable
    @SerialName("url_codec")
    data class UrlCodec(
        val encode: Boolean = true
    ) : WorkflowStep {
        override val title: String get() = if (encode) "URL Encode" else "URL Decode"
    }

    @Serializable
    @SerialName("base64_codec")
    data class Base64Codec(
        val encode: Boolean = true
    ) : WorkflowStep {
        override val title: String get() = if (encode) "Base64 Encode" else "Base64 Decode"
    }

    @Serializable
    @SerialName("add_prefix_suffix")
    data class AddPrefixSuffix(
        val prefix: String = "",
        val suffix: String = "",
        val perLine: Boolean = false
    ) : WorkflowStep {
        override val title: String get() = if (perLine) "Prefix/Suffix per line" else "Wrap prefix/suffix"
    }

    @Serializable
    @SerialName("sort_lines")
    data class SortLines(
        val descending: Boolean = false,
        val removeDuplicates: Boolean = false
    ) : WorkflowStep {
        override val title: String get() = if (descending) "Sort lines (Z–A)" else "Sort lines (A–Z)"
    }

    @Serializable
    @SerialName("sha256")
    data class ComputeSha256(
        val uppercase: Boolean = false
    ) : WorkflowStep {
        override val title: String get() = "SHA-256 hash"
    }
}

data class WorkflowValidationError(
    val stepIndex: Int,
    val stepTitle: String,
    val message: String
)

sealed interface WorkflowValidationResult {
    data object Valid : WorkflowValidationResult
    data class Invalid(val errors: List<WorkflowValidationError>) : WorkflowValidationResult
}

data class WorkflowStepTrace(
    val stepIndex: Int,
    val stepTitle: String,
    val inputLength: Int,
    val outputLength: Int
)

sealed interface WorkflowExecutionResult {
    val originalInput: String

    data class Success(
        override val originalInput: String,
        val output: String,
        val traces: List<WorkflowStepTrace>
    ) : WorkflowExecutionResult

    data class Failure(
        override val originalInput: String,
        val failedStepIndex: Int,
        val stepTitle: String,
        val errorMessage: String,
        val completedTraces: List<WorkflowStepTrace>
    ) : WorkflowExecutionResult
}

/**
 * Deterministic, validated, ordered local text workflow engine.
 * Failed validation or step execution never destroys the original input.
 */
object WorkflowEngine {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stepListSerializer = ListSerializer(WorkflowStep.serializer())

    fun encodeSteps(steps: List<WorkflowStep>): String =
        json.encodeToString(stepListSerializer, steps)

    fun decodeSteps(serialized: String): List<WorkflowStep> {
        if (serialized.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(stepListSerializer, serialized)
        }.getOrDefault(emptyList())
    }

    fun validate(steps: List<WorkflowStep>): WorkflowValidationResult {
        if (steps.isEmpty()) {
            return WorkflowValidationResult.Invalid(
                listOf(
                    WorkflowValidationError(
                        stepIndex = -1,
                        stepTitle = "Workflow",
                        message = "Add at least one step to the workflow."
                    )
                )
            )
        }

        val errors = mutableListOf<WorkflowValidationError>()
        steps.forEachIndexed { idx, step ->
            val displayNumber = idx + 1
            when (step) {
                is WorkflowStep.ReplaceText -> {
                    if (step.find.isEmpty()) {
                        errors += WorkflowValidationError(
                            stepIndex = idx,
                            stepTitle = step.title,
                            message = "Step $displayNumber (${step.title}): search text cannot be empty."
                        )
                    } else if (step.useRegex) {
                        try {
                            val opts = if (step.ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
                            Regex(step.find, opts)
                        } catch (e: PatternSyntaxException) {
                            errors += WorkflowValidationError(
                                stepIndex = idx,
                                stepTitle = step.title,
                                message = "Step $displayNumber (Regex): ${e.description ?: "invalid pattern"}."
                            )
                        }
                    }
                }
                is WorkflowStep.AddPrefixSuffix -> {
                    if (step.prefix.isEmpty() && step.suffix.isEmpty()) {
                        errors += WorkflowValidationError(
                            stepIndex = idx,
                            stepTitle = step.title,
                            message = "Step $displayNumber (${step.title}): enter a prefix or suffix."
                        )
                    }
                }
                else -> Unit
            }
        }

        return if (errors.isEmpty()) {
            WorkflowValidationResult.Valid
        } else {
            WorkflowValidationResult.Invalid(errors)
        }
    }

    fun execute(input: String, steps: List<WorkflowStep>): WorkflowExecutionResult {
        when (val validation = validate(steps)) {
            is WorkflowValidationResult.Invalid -> {
                val first = validation.errors.first()
                return WorkflowExecutionResult.Failure(
                    originalInput = input,
                    failedStepIndex = first.stepIndex,
                    stepTitle = first.stepTitle,
                    errorMessage = first.message,
                    completedTraces = emptyList()
                )
            }
            WorkflowValidationResult.Valid -> Unit
        }

        var current = input
        val traces = mutableListOf<WorkflowStepTrace>()

        steps.forEachIndexed { idx, step ->
            val stepResult = runStep(current, step)
            when (stepResult) {
                is ToolkitResult.Success -> {
                    traces += WorkflowStepTrace(
                        stepIndex = idx,
                        stepTitle = step.title,
                        inputLength = current.length,
                        outputLength = stepResult.output.length
                    )
                    current = stepResult.output
                }
                is ToolkitResult.Failure -> {
                    return WorkflowExecutionResult.Failure(
                        originalInput = input,
                        failedStepIndex = idx,
                        stepTitle = step.title,
                        errorMessage = "Step ${idx + 1} (${step.title}): ${stepResult.errorMessage}",
                        completedTraces = traces
                    )
                }
            }
        }

        return WorkflowExecutionResult.Success(
            originalInput = input,
            output = current,
            traces = traces
        )
    }

    private fun runStep(input: String, step: WorkflowStep): ToolkitResult = when (step) {
        is WorkflowStep.TrimWhitespace -> TextToolkitEngine.cleanWhitespace(input, step.mode)
        is WorkflowStep.ReplaceText -> runCatching {
            val out = if (step.useRegex) {
                val opts = if (step.ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
                Regex(step.find, opts).replace(input, step.replaceWith)
            } else {
                input.replace(step.find, step.replaceWith, ignoreCase = step.ignoreCase)
            }
            ToolkitResult.Success(out)
        }.getOrElse { error ->
            ToolkitResult.Failure(error.message ?: "Replace failed")
        }
        is WorkflowStep.ChangeCase -> when (step.targetCase) {
            TextCaseTarget.UPPER -> TextToolkitEngine.toUpperCase(input)
            TextCaseTarget.LOWER -> TextToolkitEngine.toLowerCase(input)
            TextCaseTarget.TITLE -> TextToolkitEngine.toTitleCase(input)
        }
        WorkflowStep.FormatJson -> TextToolkitEngine.formatJson(input)
        WorkflowStep.MinifyJson -> TextToolkitEngine.minifyJson(input)
        is WorkflowStep.UrlCodec -> if (step.encode) {
            TextToolkitEngine.urlEncode(input)
        } else {
            TextToolkitEngine.urlDecode(input)
        }
        is WorkflowStep.Base64Codec -> if (step.encode) {
            TextToolkitEngine.base64Encode(input)
        } else {
            TextToolkitEngine.base64Decode(input)
        }
        is WorkflowStep.AddPrefixSuffix -> {
            val out = if (step.perLine) {
                input.replace("\r\n", "\n")
                    .split('\n')
                    .joinToString("\n") { line -> "${step.prefix}$line${step.suffix}" }
            } else {
                "${step.prefix}$input${step.suffix}"
            }
            ToolkitResult.Success(out)
        }
        is WorkflowStep.SortLines -> {
            val lines = input.replace("\r\n", "\n").split('\n')
            val processed = if (step.removeDuplicates) lines.distinct() else lines
            val sorted = if (step.descending) {
                processed.sortedDescending()
            } else {
                processed.sorted()
            }
            ToolkitResult.Success(sorted.joinToString("\n"))
        }
        is WorkflowStep.ComputeSha256 -> TextToolkitEngine.sha256Hex(input, step.uppercase)
    }
}
