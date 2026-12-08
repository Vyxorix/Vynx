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
 * Filter buckets for the Clipboard history workspace.
 */
enum class ClipboardFilter(val label: String) {
    ACTIVE("History"),
    PINNED("Pinned"),
    FAVORITES("Favorites"),
    ARCHIVED("Archive"),
    TRASH("Trash")
}

/**
 * Origin of a captured clipboard entry.
 */
enum class CaptureSource(val storageValue: String, val displayLabel: String) {
    MANUAL("manual", "Manual entry"),
    CLIPBOARD("clipboard", "Clipboard"),
    SHARE_SHEET("share_sheet", "Share Sheet")
}

/**
 * Rich clipboard entry combining core item metadata with collection and tags.
 */
data class ClipboardEntry(
    val item: ContentItem,
    val collection: WorkspaceCollection?,
    val tags: List<Tag>
)

/**
 * Outcome of capturing text into VYNX clipboard history.
 */
sealed interface CaptureResult {
    data class Created(val itemId: String) : CaptureResult
    data class DuplicateUpdated(val itemId: String) : CaptureResult
    data object EmptyInput : CaptureResult
}

/**
 * Pending text shared into VYNX via Android Share Sheet.
 */
data class SharedTextPayload(
    val text: String,
    val title: String? = null
)

/**
 * Shared file descriptor resolved from Android Share Sheet `EXTRA_STREAM`.
 */
data class SharedFilePayload(
    val uriString: String,
    val fileName: String,
    val mimeType: String
)

/**
 * Unified Share Sheet payload supporting text, URLs, and non-video file attachments.
 */
data class SharedIntakePayload(
    val text: String? = null,
    val title: String? = null,
    val files: List<SharedFilePayload> = emptyList(),
    val rejectedVideoCount: Int = 0
)

/**
 * Supported quick actions triggered from Home widgets or Android app shortcuts.
 */
enum class VynxQuickAction {
    QUICK_CAPTURE,
    NEW_NOTE,
    OPEN_SEARCH,
    OPEN_TOOLS,
    OPEN_BACKUP
}
