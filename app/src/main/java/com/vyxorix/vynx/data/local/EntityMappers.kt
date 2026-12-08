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

package com.vyxorix.vynx.data.local

import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import com.vyxorix.vynx.core.database.entity.TemplateEntity
import com.vyxorix.vynx.core.database.entity.WorkflowEntity
import com.vyxorix.vynx.core.database.model.ContentItemWithDetails
import com.vyxorix.vynx.domain.model.ClipboardEntry
import com.vyxorix.vynx.domain.model.ContentItem
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.domain.model.WorkspaceTemplate
import com.vyxorix.vynx.domain.model.WorkspaceWorkflow
import com.vyxorix.vynx.domain.workflows.WorkflowEngine

fun ContentItemEntity.toDomain(): ContentItem = ContentItem(
    id = id,
    title = title,
    contentType = contentType,
    textContent = textContent,
    source = source,
    collectionId = collectionId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastAccessedAt = lastAccessedAt,
    pinned = pinned,
    favorite = favorite,
    archived = archived,
    expiresAt = expiresAt,
    deletedAt = deletedAt,
    protectionScope = protectionScope,
    contentFormat = contentFormat,
    languageLabel = languageLabel
)

fun CollectionEntity.toDomain(): WorkspaceCollection = WorkspaceCollection(
    id = id,
    name = name,
    description = description,
    parentId = parentId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    sortOrder = sortOrder,
    colorHex = colorHex,
    iconName = iconName,
    pinned = pinned,
    favorite = favorite
)

fun TagEntity.toDomain(): Tag = Tag(
    id = id,
    name = name,
    colorHex = colorHex,
    createdAt = createdAt
)

fun ContentItemWithDetails.toClipboardEntry(): ClipboardEntry = ClipboardEntry(
    item = item.toDomain(),
    collection = collection?.toDomain(),
    tags = tags.map { it.toDomain() }.sortedBy { it.name.lowercase() }
)

fun ContentItemWithDetails.toWorkspaceEntry(): WorkspaceEntry = WorkspaceEntry(
    item = item.toDomain(),
    collection = collection?.toDomain(),
    tags = tags.map { it.toDomain() }.sortedBy { it.name.lowercase() }
)

fun TemplateEntity.toDomain(): WorkspaceTemplate = WorkspaceTemplate(
    id = id,
    name = name,
    content = content,
    category = category,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned,
    favorite = favorite
)

fun WorkflowEntity.toDomain(): WorkspaceWorkflow = WorkspaceWorkflow(
    id = id,
    name = name,
    description = description,
    steps = WorkflowEngine.decodeSteps(serializedSteps),
    createdAt = createdAt,
    updatedAt = updatedAt,
    pinned = pinned
)
