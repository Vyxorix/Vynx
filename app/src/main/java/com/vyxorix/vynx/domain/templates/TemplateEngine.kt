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

package com.vyxorix.vynx.domain.templates

/**
 * Behavior when rendering a template while some variables do not have provided values.
 */
enum class MissingVariablePolicy(val label: String) {
    KEEP_PLACEHOLDER("Keep {{var}}"),
    EMPTY_STRING("Replace with blank"),
    FAIL_ON_MISSING("Require all variables")
}

sealed interface TemplateRenderResult {
    data class Success(
        val renderedText: String,
        val substitutedCount: Int,
        val unresolvedVariables: List<String>
    ) : TemplateRenderResult

    data class MissingVariables(
        val missingKeys: List<String>
    ) : TemplateRenderResult
}

/**
 * Deterministic single-pass template parser and renderer.
 *
 * Syntax:
 * - Variables: `{{variable_name}}` (leading/trailing whitespace inside braces is trimmed)
 * - Escaping: `\{{` renders literal `{{` and `\}}` renders literal `}}`
 * - Replaced values are written verbatim and never re-parsed for nested placeholders.
 */
object TemplateEngine {

    private sealed interface Token {
        data class Literal(val text: String) : Token
        data class Variable(val rawPlaceholder: String, val key: String) : Token
    }

    /**
     * Returns distinct variable names in order of first appearance, ignoring escaped braces.
     */
    fun extractVariables(template: String): List<String> =
        tokenize(template)
            .filterIsInstance<Token.Variable>()
            .map { it.key }
            .distinct()

    /**
     * Renders [template] using [values] and [missingPolicy].
     */
    fun render(
        template: String,
        values: Map<String, String>,
        missingPolicy: MissingVariablePolicy = MissingVariablePolicy.KEEP_PLACEHOLDER
    ): TemplateRenderResult {
        val tokens = tokenize(template)
        val missingKeys = mutableListOf<String>()
        var substitutedCount = 0
        val out = StringBuilder(template.length)

        for (token in tokens) {
            when (token) {
                is Token.Literal -> out.append(token.text)
                is Token.Variable -> {
                    val provided = values[token.key]
                    if (provided != null && provided.isNotEmpty()) {
                        out.append(provided)
                        substitutedCount++
                    } else if (provided != null && missingPolicy == MissingVariablePolicy.EMPTY_STRING) {
                        substitutedCount++
                    } else {
                        missingKeys += token.key
                        when (missingPolicy) {
                            MissingVariablePolicy.KEEP_PLACEHOLDER -> out.append(token.rawPlaceholder)
                            MissingVariablePolicy.EMPTY_STRING -> Unit
                            MissingVariablePolicy.FAIL_ON_MISSING -> Unit
                        }
                    }
                }
            }
        }

        val distinctMissing = missingKeys.distinct()
        if (missingPolicy == MissingVariablePolicy.FAIL_ON_MISSING && distinctMissing.isNotEmpty()) {
            return TemplateRenderResult.MissingVariables(distinctMissing)
        }

        return TemplateRenderResult.Success(
            renderedText = out.toString(),
            substitutedCount = substitutedCount,
            unresolvedVariables = distinctMissing
        )
    }

    private fun tokenize(template: String): List<Token> {
        if (template.isEmpty()) return emptyList()
        val tokens = mutableListOf<Token>()
        val literalBuffer = StringBuilder()
        var i = 0
        val len = template.length

        fun flushLiteral() {
            if (literalBuffer.isNotEmpty()) {
                tokens += Token.Literal(literalBuffer.toString())
                literalBuffer.setLength(0)
            }
        }

        while (i < len) {
            // Escaped braces: \{{ or \}}
            if (template[i] == '\\' && i + 2 < len) {
                val nextTwo = template.substring(i + 1, i + 3)
                if (nextTwo == "{{" || nextTwo == "}}") {
                    literalBuffer.append(nextTwo)
                    i += 3
                    continue
                }
            }

            // Placeholder opening {{
            if (template[i] == '{' && i + 1 < len && template[i + 1] == '{') {
                val closeIdx = template.indexOf("}}", startIndex = i + 2)
                if (closeIdx != -1) {
                    val inner = template.substring(i + 2, closeIdx)
                    val trimmedKey = inner.trim()
                    if (trimmedKey.isNotEmpty() && !trimmedKey.contains('\n') && !trimmedKey.contains('\r') && !trimmedKey.contains("{{")) {
                        flushLiteral()
                        tokens += Token.Variable(
                            rawPlaceholder = template.substring(i, closeIdx + 2),
                            key = trimmedKey
                        )
                        i = closeIdx + 2
                        continue
                    }
                }
            }

            literalBuffer.append(template[i])
            i++
        }

        flushLiteral()
        return tokens
    }
}
