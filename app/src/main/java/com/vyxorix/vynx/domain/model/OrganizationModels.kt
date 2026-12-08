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
 * Filter categories for the Notes & Collections organization workspace.
 */
enum class OrganizationFilter(val label: String) {
    ALL("All"),
    NOTES("Notes"),
    SNIPPETS("Snippets"),
    CLIPBOARD("Clipboard"),
    UNASSIGNED("Unassigned"),
    PINNED("Pinned"),
    FAVORITES("Favorites"),
    ARCHIVED("Archive"),
    TRASH("Trash")
}

/**
 * Unified domain entry combining a [ContentItem] with its collection and tags.
 */
data class WorkspaceEntry(
    val item: ContentItem,
    val collection: WorkspaceCollection?,
    val tags: List<Tag>
)

/**
 * Collection summary including item and nested child counts.
 */
data class CollectionSummary(
    val collection: WorkspaceCollection,
    val activeItemCount: Int,
    val childCollectionCount: Int
)

/**
 * Tag summary including usage count across active workspace items.
 */
data class TagSummary(
    val tag: Tag,
    val itemCount: Int
)

/**
 * Explicit user choice when deleting a non-empty collection.
 */
sealed interface CollectionDeleteStrategy {
    data object MoveItemsToUnassigned : CollectionDeleteStrategy
    data class MoveItemsToCollection(val targetCollectionId: String) : CollectionDeleteStrategy
    data object MoveItemsToTrash : CollectionDeleteStrategy
}

/**
 * Built-in collection accent palette (ARGB Long values).
 */
object CollectionPalette {
    val colors: List<Pair<String, Long>> = listOf(
        "Amber" to 0xFFFFB020L,
        "Emerald" to 0xFF34D399L,
        "Sky" to 0xFF38BDF8L,
        "Violet" to 0xFFA78BFAL,
        "Rose" to 0xFFFB7185L,
        "Slate" to 0xFF94A3B8L
    )

    val icons: List<Pair<String, String>> = listOf(
        "folder" to "Folder",
        "note" to "Notes",
        "code" to "Code",
        "terminal" to "Terminal",
        "bookmark" to "Bookmark",
        "work" to "Work",
        "idea" to "Ideas",
        "star" to "Star"
    )
}
