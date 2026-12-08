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

package com.vyxorix.vynx.domain.model

/**
 * Domain model representing a stored workspace item in VYNX.
 */
data class ContentItem(
    val id: String,
    val title: String,
    val contentType: ContentType,
    val textContent: String,
    val source: String?,
    val collectionId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean,
    val archived: Boolean,
    val expiresAt: Long?,
    val deletedAt: Long?,
    val protectionScope: ProtectionScope,
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    val languageLabel: String? = null
)

/**
 * Domain model representing a user collection or nested folder.
 */
data class WorkspaceCollection(
    val id: String,
    val name: String,
    val description: String,
    val parentId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val sortOrder: Int,
    val colorHex: Long?,
    val iconName: String?,
    val pinned: Boolean,
    val favorite: Boolean
)

/**
 * Domain model representing an item tag.
 */
data class Tag(
    val id: String,
    val name: String,
    val colorHex: Long?,
    val createdAt: Long
)

/**
 * Aggregated real-time workspace summary shown on the Home dashboard shell.
 */
data class DashboardSummary(
    val totalActiveItems: Int = 0,
    val totalCollections: Int = 0,
    val totalTags: Int = 0,
    val pinnedItems: List<ContentItem> = emptyList(),
    val recentItems: List<ContentItem> = emptyList(),
    val favoriteCollections: List<WorkspaceCollection> = emptyList()
)
