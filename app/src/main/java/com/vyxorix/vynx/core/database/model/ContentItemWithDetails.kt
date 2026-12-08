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

package com.vyxorix.vynx.core.database.model

import androidx.room.Embedded
import androidx.room.Junction
import androidx.room.Relation
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.TagEntity

/**
 * Room relation projection bundling a [ContentItemEntity] with its optional collection and tags.
 */
data class ContentItemWithDetails(
    @Embedded
    val item: ContentItemEntity,
    @Relation(
        parentColumn = "collection_id",
        entityColumn = "id"
    )
    val collection: CollectionEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ItemTagCrossRefEntity::class,
            parentColumn = "item_id",
            entityColumn = "tag_id"
        )
    )
    val tags: List<TagEntity>
)
