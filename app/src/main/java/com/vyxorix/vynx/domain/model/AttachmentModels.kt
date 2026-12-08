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
 * Domain model representing a file or image attached to a workspace item.
 */
data class WorkspaceAttachment(
    val id: String,
    val itemId: String,
    val blobFileName: String,
    val originalFileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val checksumSha256: String,
    val createdAt: Long
)
