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

package com.vyxorix.vynx.data.search

import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.WorkspaceEntry

/**
 * Query sanitization, FTS4 expression construction, multi-field token verification,
 * and deterministic relevance scoring helpers.
 */
object SearchQueryUtils {

    private val FTS_WORD_REGEX = Regex("[\\p{L}\\p{N}_]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalizeQuery(raw: String): String = raw.trim()

    fun extractTokens(normalizedQuery: String): List<String> =
        normalizedQuery
            .lowercase()
            .split(WHITESPACE_REGEX)
            .map { rawToken ->
                rawToken.trim('"').ifEmpty { rawToken }
            }
            .filter { it.isNotBlank() }
            .distinct()

    fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    /**
     * Converts a user query into a safe SQLite FTS4 MATCH expression with prefix matching (`"word"*`).
     * Returns null when the query has no word tokens (e.g. punctuation-only input).
     */
    fun buildFtsOrQuery(normalizedQuery: String): String? {
        val wordTokens = FTS_WORD_REGEX.findAll(normalizedQuery)
            .map { it.value.replace("\"", "").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
        if (wordTokens.isEmpty()) return null
        return wordTokens.joinToString(separator = " OR ") { "\"$it\"*" }
    }

    /**
     * Checks that every query token appears in at least one searchable field of [entry].
     */
    fun matchesAllTokens(entry: WorkspaceEntry, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val title = entry.item.title.lowercase()
        val body = entry.item.textContent.lowercase()
        val source = entry.item.source.orEmpty().lowercase()
        val language = entry.item.languageLabel.orEmpty().lowercase()
        val collectionName = entry.collection?.name.orEmpty().lowercase()
        val collectionDescription = entry.collection?.description.orEmpty().lowercase()
        val tagNames = entry.tags.map { it.name.lowercase() }

        return tokens.all { token ->
            title.contains(token) ||
                body.contains(token) ||
                source.contains(token) ||
                language.contains(token) ||
                collectionName.contains(token) ||
                collectionDescription.contains(token) ||
                tagNames.any { it.contains(token) }
        }
    }

    /**
     * Scores [entry] deterministically against [normalizedQuery] and [tokens], and returns a
     * concise label indicating the primary matched field.
     */
    fun scoreEntry(
        entry: WorkspaceEntry,
        normalizedQuery: String,
        tokens: List<String>
    ): Pair<Int, String> {
        if (normalizedQuery.isBlank() || tokens.isEmpty()) {
            val base = (if (entry.item.pinned) 20 else 0) + (if (entry.item.favorite) 10 else 0)
            return base to defaultTypeBadge(entry.item.contentType)
        }

        val phrase = normalizedQuery.lowercase()
        val title = entry.item.title.lowercase()
        val body = entry.item.textContent.lowercase()
        val source = entry.item.source.orEmpty().lowercase()
        val language = entry.item.languageLabel.orEmpty().lowercase()
        val collectionName = entry.collection?.name.orEmpty().lowercase()
        val tagNames = entry.tags.map { it.name.lowercase() }

        var score = 0
        var bestFieldScore = 0
        var bestFieldLabel = defaultTypeBadge(entry.item.contentType)

        fun considerLabel(fieldScore: Int, label: String) {
            if (fieldScore > bestFieldScore) {
                bestFieldScore = fieldScore
                bestFieldLabel = label
            }
        }

        // Title matches
        var titleScore = 0
        if (title == phrase) titleScore += 1000
        else if (title.startsWith(phrase)) titleScore += 500
        else if (title.contains(phrase)) titleScore += 300
        titleScore += tokens.count { title.contains(it) } * 120
        if (titleScore > 0) {
            score += titleScore
            considerLabel(titleScore, "Title")
        }

        // Tag matches
        var tagScore = 0
        if (tagNames.any { it == phrase }) tagScore += 220
        tagScore += tokens.count { tok -> tagNames.any { it.contains(tok) } } * 110
        if (tagScore > 0) {
            score += tagScore
            considerLabel(tagScore, "Tag")
        }

        // Collection matches
        var collectionScore = 0
        if (collectionName == phrase && collectionName.isNotEmpty()) collectionScore += 190
        else if (collectionName.contains(phrase) && collectionName.isNotEmpty()) collectionScore += 130
        collectionScore += tokens.count { collectionName.isNotEmpty() && collectionName.contains(it) } * 85
        if (collectionScore > 0) {
            score += collectionScore
            considerLabel(collectionScore, "Collection")
        }

        // Language / source metadata matches
        var metaScore = 0
        if (language.isNotEmpty() && tokens.any { language.contains(it) }) metaScore += 90
        if (source.isNotEmpty() && tokens.any { source.contains(it) }) metaScore += 75
        if (metaScore > 0) {
            score += metaScore
            considerLabel(metaScore, if (language.isNotEmpty()) language else "Metadata")
        }

        // Body / URL / file text matches
        var bodyScore = 0
        if (body.contains(phrase)) bodyScore += 95
        bodyScore += tokens.count { body.contains(it) } * 35
        if (bodyScore > 0) {
            score += bodyScore
            considerLabel(
                bodyScore,
                if (entry.item.contentType == ContentType.URL) "URL" else "Content"
            )
        }

        if (entry.item.pinned) score += 15
        if (entry.item.favorite) score += 10

        return score to bestFieldLabel
    }

    private fun defaultTypeBadge(contentType: ContentType): String = when (contentType) {
        ContentType.CLIPBOARD -> "Clipboard"
        ContentType.NOTE -> "Note"
        ContentType.MARKDOWN -> "Markdown"
        ContentType.CODE_SNIPPET -> "Code"
        ContentType.URL -> "URL"
        ContentType.DOCUMENT, ContentType.FILE, ContentType.IMAGE -> "File"
        ContentType.TEMPLATE, ContentType.WORKFLOW -> "Template"
        ContentType.TEXT -> "Text"
    }
}
