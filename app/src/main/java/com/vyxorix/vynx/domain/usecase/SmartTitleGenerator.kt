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

package com.vyxorix.vynx.domain.usecase

import com.vyxorix.vynx.domain.model.ContentType
import java.net.URI

/**
 * Generates clean, human-readable titles when users save content without an explicit title.
 */
object SmartTitleGenerator {

    private const val MAX_TITLE_LENGTH = 48
    private const val SHORT_FRAGMENT_MAX_LENGTH = 8

    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val markdownHeadingRegex = Regex("^#{1,6}\\s+(.+)$")
    private val jsonKeyRegex = Regex("\"([^\"]{1,28})\"\\s*:")
    private val codeIndicators = listOf(
        "fun ", "class ", "interface ", "import ", "package ", "const ", "let ", "var ",
        "function ", "def ", "SELECT ", "INSERT ", "UPDATE ", "CREATE TABLE", "#!/", "=>"
    )

    fun generate(
        explicitTitle: String?,
        content: String,
        contentType: ContentType = ContentType.CLIPBOARD,
        languageLabel: String? = null
    ): String {
        val cleanedExplicit = explicitTitle?.trim().orEmpty()
        if (cleanedExplicit.isNotEmpty()) {
            return cleanedExplicit
        }

        val trimmed = content.trim()
        if (trimmed.isEmpty()) {
            return defaultFallback(contentType)
        }

        // URL detection
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return formatUrlTitle(trimmed)
        }

        // Single-line email detection
        if (!trimmed.contains('\n') && emailRegex.matches(trimmed)) {
            return "Email · $trimmed"
        }

        // JSON detection
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
            (trimmed.startsWith("[") && trimmed.endsWith("]"))
        ) {
            val firstKey = jsonKeyRegex.find(trimmed)?.groupValues?.getOrNull(1)
            return if (!firstKey.isNullOrBlank()) "JSON · $firstKey" else "JSON snippet"
        }

        val firstNonBlankLine = trimmed.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return defaultFallback(contentType)

        // Markdown heading
        val headingMatch = markdownHeadingRegex.matchEntire(firstNonBlankLine)
        if (headingMatch != null) {
            return truncateAtWordBoundary(headingMatch.groupValues[1].trim())
        }

        // Code snippet detection
        if (contentType == ContentType.CODE_SNIPPET || looksLikeCode(trimmed)) {
            val prefix = languageLabel?.takeIf { it.isNotBlank() } ?: "Code"
            val summary = truncateAtWordBoundary(firstNonBlankLine, 34)
            return "$prefix · $summary"
        }

        // Avoid bare raw fragments like "2s" or "abc" as the entire card title
        if (!trimmed.contains('\n') &&
            !trimmed.contains(' ') &&
            trimmed.length <= SHORT_FRAGMENT_MAX_LENGTH
        ) {
            val label = when (contentType) {
                ContentType.CLIPBOARD -> "Quick clip"
                ContentType.NOTE, ContentType.MARKDOWN -> "Quick note"
                else -> "Snippet"
            }
            return "$label · \"$trimmed\""
        }

        return truncateAtWordBoundary(firstNonBlankLine)
    }

    private fun formatUrlTitle(urlText: String): String {
        val firstToken = urlText.lineSequence().first().trim().split(Regex("\\s+")).first()
        return runCatching {
            val uri = URI(firstToken)
            val host = uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
            val path = uri.path?.trimEnd('/')?.takeIf { it.isNotBlank() }
            when {
                host != null && path != null -> "Link · ${truncateAtWordBoundary("$host$path", 38)}"
                host != null -> "Link · $host"
                else -> "Link · ${truncateAtWordBoundary(firstToken, 38)}"
            }
        }.getOrElse {
            "Link · ${truncateAtWordBoundary(firstToken, 38)}"
        }
    }

    private fun looksLikeCode(text: String): Boolean {
        if (text.contains("```")) return true
        return codeIndicators.any { indicator -> text.contains(indicator) }
    }

    private fun truncateAtWordBoundary(text: String, maxLen: Int = MAX_TITLE_LENGTH): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.length <= maxLen) return normalized
        val candidate = normalized.take(maxLen)
        val lastSpace = candidate.lastIndexOf(' ')
        val cut = if (lastSpace > maxLen / 2) candidate.substring(0, lastSpace) else candidate
        return cut.trimEnd() + "…"
    }

    private fun defaultFallback(contentType: ContentType): String = when (contentType) {
        ContentType.NOTE, ContentType.MARKDOWN -> "Untitled note"
        ContentType.CODE_SNIPPET -> "Untitled snippet"
        else -> "Clipboard entry"
    }
}
