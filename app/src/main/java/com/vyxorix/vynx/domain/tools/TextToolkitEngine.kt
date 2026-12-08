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

package com.vyxorix.vynx.domain.tools

import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.regex.PatternSyntaxException
import kotlin.coroutines.coroutineContext

enum class ToolCategory(val label: String) {
    DEVELOPER("Developer"),
    TEXT("Text"),
    ENCODING("Encoding & Security")
}

/**
 * Built-in offline utilities included in Phase 5 Text Toolkit.
 */
enum class ToolkitTool(
    val title: String,
    val subtitle: String,
    val category: ToolCategory
) {
    JSON(
        title = "JSON Formatter & Minifier",
        subtitle = "Format, validate syntax, and minify JSON",
        category = ToolCategory.DEVELOPER
    ),
    CASE_CONVERTER(
        title = "Case Converter",
        subtitle = "Uppercase, lowercase, and title case",
        category = ToolCategory.TEXT
    ),
    WHITESPACE(
        title = "Whitespace Cleanup",
        subtitle = "Trim edges, collapse spaces and blank lines",
        category = ToolCategory.TEXT
    ),
    COUNTER(
        title = "Word & Character Counter",
        subtitle = "Words, characters, lines, sentences, and bytes",
        category = ToolCategory.TEXT
    ),
    URL(
        title = "URL Encode / Decode",
        subtitle = "Percent-encode or decode text safely",
        category = ToolCategory.ENCODING
    ),
    BASE64(
        title = "Base64 Encode / Decode",
        subtitle = "Convert UTF-8 text to and from Base64",
        category = ToolCategory.ENCODING
    ),
    SHA256(
        title = "SHA-256 Hash",
        subtitle = "Generate cryptographic SHA-256 digest",
        category = ToolCategory.ENCODING
    ),
    REGEX(
        title = "Regex Tester",
        subtitle = "Test patterns, flags, matches, and groups",
        category = ToolCategory.DEVELOPER
    ),
    MARKDOWN(
        title = "Markdown Preview",
        subtitle = "Live offline Markdown rendering",
        category = ToolCategory.TEXT
    )
}

enum class WhitespaceCleanMode(val label: String) {
    STANDARD("Clean paragraphs"),
    SINGLE_LINE("Single line"),
    TRIM_LINES("Trim line edges")
}

sealed interface ToolkitResult {
    data class Success(
        val output: String,
        val summary: String? = null
    ) : ToolkitResult

    data class Failure(val errorMessage: String) : ToolkitResult
}

data class TextMetrics(
    val charactersWithSpaces: Int = 0,
    val charactersWithoutSpaces: Int = 0,
    val words: Int = 0,
    val lines: Int = 0,
    val sentences: Int = 0,
    val utf8Bytes: Int = 0
)

data class RegexFlags(
    val ignoreCase: Boolean = false,
    val multiline: Boolean = false,
    val dotMatchesAll: Boolean = false
)

data class RegexMatchDetail(
    val index: Int,
    val start: Int,
    val end: Int,
    val matchedText: String,
    val groups: List<String?>
)

sealed interface RegexTestResult {
    data class Valid(
        val totalMatches: Int,
        val truncated: Boolean,
        val matches: List<RegexMatchDetail>
    ) : RegexTestResult

    data class Invalid(val errorMessage: String) : RegexTestResult
}

/**
 * Pure Kotlin, offline-first text transformation, encoding, hashing, counting,
 * JSON validation, and regex engine.
 */
object TextToolkitEngine {

    private val prettyJson = Json {
        prettyPrint = true
    }

    private val compactJson = Json {
        prettyPrint = false
    }

    private val WORD_REGEX = Regex("\\S+")
    private val HORIZONTAL_SPACE_REGEX = Regex("[ \\t\\u00A0]+")
    private val MULTIPLE_NEWLINES_REGEX = Regex("\\n{3,}")
    private val ANY_WHITESPACE_REGEX = Regex("\\s+")
    private val SENTENCE_SPLIT_REGEX = Regex("[.!?]+(?:\\s+|$)")

    fun formatJson(input: String): ToolkitResult {
        if (input.isBlank()) {
            return ToolkitResult.Failure("Enter JSON input to format or validate.")
        }
        return parseJson(input).fold(
            onSuccess = { element ->
                ToolkitResult.Success(
                    output = prettyJson.encodeToString(JsonElement.serializer(), element),
                    summary = describeJsonElement(element)
                )
            },
            onFailure = { error -> ToolkitResult.Failure(error) }
        )
    }

    fun minifyJson(input: String): ToolkitResult {
        if (input.isBlank()) {
            return ToolkitResult.Failure("Enter JSON input to minify.")
        }
        return parseJson(input).fold(
            onSuccess = { element ->
                ToolkitResult.Success(
                    output = compactJson.encodeToString(JsonElement.serializer(), element),
                    summary = describeJsonElement(element)
                )
            },
            onFailure = { error -> ToolkitResult.Failure(error) }
        )
    }

    fun validateJson(input: String): ToolkitResult {
        if (input.isBlank()) {
            return ToolkitResult.Failure("Enter JSON input to validate.")
        }
        return parseJson(input).fold(
            onSuccess = { element ->
                ToolkitResult.Success(
                    output = prettyJson.encodeToString(JsonElement.serializer(), element),
                    summary = describeJsonElement(element)
                )
            },
            onFailure = { error -> ToolkitResult.Failure(error) }
        )
    }

    fun toUpperCase(input: String): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to convert.")
        val result = input.uppercase(Locale.getDefault())
        return ToolkitResult.Success(result, "Converted ${result.length} characters to uppercase")
    }

    fun toLowerCase(input: String): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to convert.")
        val result = input.lowercase(Locale.getDefault())
        return ToolkitResult.Success(result, "Converted ${result.length} characters to lowercase")
    }

    fun toTitleCase(input: String): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to convert.")
        val locale = Locale.getDefault()
        val out = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input) {
            if (ch.isWhitespace() || ch == '-' || ch == '_' || ch == '/') {
                out.append(ch)
                capitalizeNext = true
            } else if (capitalizeNext) {
                out.append(ch.titlecase(locale))
                capitalizeNext = false
            } else {
                out.append(ch.lowercase(locale))
            }
        }
        return ToolkitResult.Success(out.toString(), "Converted to title case")
    }

    fun cleanWhitespace(input: String, mode: WhitespaceCleanMode = WhitespaceCleanMode.STANDARD): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to clean.")
        val normalizedNewlines = input.replace("\r\n", "\n").replace('\r', '\n')
        val cleaned = when (mode) {
            WhitespaceCleanMode.STANDARD -> {
                val trimmedLines = normalizedNewlines.lines().joinToString("\n") { line ->
                    line.trim().replace(HORIZONTAL_SPACE_REGEX, " ")
                }
                trimmedLines.replace(MULTIPLE_NEWLINES_REGEX, "\n\n").trim()
            }
            WhitespaceCleanMode.SINGLE_LINE -> {
                normalizedNewlines.replace(ANY_WHITESPACE_REGEX, " ").trim()
            }
            WhitespaceCleanMode.TRIM_LINES -> {
                normalizedNewlines.lines().joinToString("\n") { it.trim() }.trim('\n')
            }
        }
        val removed = (input.length - cleaned.length).coerceAtLeast(0)
        return ToolkitResult.Success(
            output = cleaned,
            summary = if (removed == 0) "No extra whitespace found" else "Removed $removed characters"
        )
    }

    fun countTextMetrics(input: String): TextMetrics {
        if (input.isEmpty()) return TextMetrics()
        val charsWithoutSpaces = input.count { !it.isWhitespace() }
        val words = WORD_REGEX.findAll(input).count()
        val lines = input.replace("\r\n", "\n").split('\n').size
        val sentences = if (charsWithoutSpaces == 0) {
            0
        } else {
            input.split(SENTENCE_SPLIT_REGEX).count { it.isNotBlank() }
        }
        val utf8Bytes = input.toByteArray(Charsets.UTF_8).size
        return TextMetrics(
            charactersWithSpaces = input.length,
            charactersWithoutSpaces = charsWithoutSpaces,
            words = words,
            lines = lines,
            sentences = sentences,
            utf8Bytes = utf8Bytes
        )
    }

    fun urlEncode(input: String): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to URL-encode.")
        val encoded = URLEncoder.encode(input, Charsets.UTF_8.name()).replace("+", "%20")
        return ToolkitResult.Success(encoded, "URL-encoded (${encoded.length} chars)")
    }

    fun urlDecode(input: String): ToolkitResult {
        if (input.isBlank()) return ToolkitResult.Failure("Enter URL-encoded text to decode.")
        return runCatching {
            val decoded = URLDecoder.decode(input.trim(), Charsets.UTF_8.name())
            ToolkitResult.Success(decoded, "URL-decoded (${decoded.length} chars)")
        }.getOrElse { error ->
            ToolkitResult.Failure(
                "Invalid URL-encoded input: ${error.message ?: "malformed percent escape"}"
            )
        }
    }

    fun base64Encode(input: String): ToolkitResult {
        if (input.isEmpty()) return ToolkitResult.Failure("Enter text to Base64-encode.")
        val encoded = Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))
        return ToolkitResult.Success(encoded, "Base64-encoded (${encoded.length} chars)")
    }

    fun base64Decode(input: String): ToolkitResult {
        val compact = input.filterNot { it.isWhitespace() }
        if (compact.isEmpty()) return ToolkitResult.Failure("Enter Base64 text to decode.")
        return runCatching {
            val bytes = Base64.getDecoder().decode(compact)
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val decoded = decoder.decode(ByteBuffer.wrap(bytes)).toString()
            ToolkitResult.Success(decoded, "Decoded ${bytes.size} UTF-8 bytes")
        }.getOrElse { error ->
            ToolkitResult.Failure("Invalid Base64 or non-UTF-8 input: ${error.message ?: "decode failed"}")
        }
    }

    fun sha256Hex(input: String, uppercase: Boolean = false): ToolkitResult {
        val digestBytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        val hex = digestBytes.joinToString(separator = "") { byte ->
            "%02x".format(Locale.ROOT, byte.toInt() and 0xFF)
        }
        val formatted = if (uppercase) hex.uppercase(Locale.ROOT) else hex
        val inputBytes = input.toByteArray(Charsets.UTF_8).size
        return ToolkitResult.Success(
            output = formatted,
            summary = "SHA-256 · 64 hex chars ($inputBytes input bytes)"
        )
    }

    suspend fun testRegex(
        pattern: String,
        input: String,
        flags: RegexFlags = RegexFlags(),
        maxDisplayedMatches: Int = 200,
        maxCountedMatches: Int = 5_000
    ): RegexTestResult {
        if (pattern.isEmpty()) {
            return RegexTestResult.Invalid("Enter a regular expression pattern.")
        }
        val options = buildSet {
            if (flags.ignoreCase) add(RegexOption.IGNORE_CASE)
            if (flags.multiline) add(RegexOption.MULTILINE)
            if (flags.dotMatchesAll) add(RegexOption.DOT_MATCHES_ALL)
        }
        val regex = try {
            Regex(pattern, options)
        } catch (e: PatternSyntaxException) {
            val detail = e.description ?: "Invalid syntax"
            val indexNote = if (e.index >= 0) " at index ${e.index}" else ""
            return RegexTestResult.Invalid("Invalid regex$indexNote: $detail")
        }

        val details = mutableListOf<RegexMatchDetail>()
        var totalCount = 0
        var truncated = false
        for (match in regex.findAll(input)) {
            coroutineContext.ensureActive()
            if (totalCount < maxDisplayedMatches) {
                details += RegexMatchDetail(
                    index = totalCount + 1,
                    start = match.range.first,
                    end = match.range.last + 1,
                    matchedText = match.value,
                    groups = match.groupValues.drop(1)
                )
            }
            totalCount++
            if (totalCount >= maxCountedMatches) {
                truncated = true
                break
            }
        }

        return RegexTestResult.Valid(
            totalMatches = totalCount,
            truncated = truncated,
            matches = details
        )
    }

    private fun parseJson(input: String): ParseJsonOutcome {
        return try {
            ParseJsonOutcome.Ok(compactJson.parseToJsonElement(input.trim()))
        } catch (e: SerializationException) {
            ParseJsonOutcome.Err(cleanSerializationError(e.message))
        } catch (e: IllegalArgumentException) {
            ParseJsonOutcome.Err("Invalid JSON: ${e.message ?: "malformed syntax"}")
        }
    }

    private fun cleanSerializationError(raw: String?): String {
        val message = raw?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        return if (message.isBlank()) {
            "Invalid JSON syntax."
        } else {
            "Invalid JSON: $message"
        }
    }

    private fun describeJsonElement(element: JsonElement): String = when (element) {
        is JsonObject -> "Valid JSON object · ${element.size} top-level keys"
        is JsonArray -> "Valid JSON array · ${element.size} items"
        else -> "Valid JSON value"
    }

    private sealed interface ParseJsonOutcome {
        data class Ok(val element: JsonElement) : ParseJsonOutcome
        data class Err(val message: String) : ParseJsonOutcome

        inline fun <T> fold(onSuccess: (JsonElement) -> T, onFailure: (String) -> T): T =
            when (this) {
                is Ok -> onSuccess(element)
                is Err -> onFailure(message)
            }
    }
}
