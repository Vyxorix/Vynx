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

import com.vyxorix.vynx.core.database.dao.TagDao
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import java.util.UUID

/**
 * Shared helper for case-insensitive tag resolution and item-tag linking inside transactions.
 */
object TagSyncHelper {

    suspend fun attachTags(
        tagDao: TagDao,
        itemId: String,
        tagNames: List<String>,
        now: Long,
        replaceExisting: Boolean
    ) {
        if (replaceExisting) {
            tagDao.deleteCrossRefsForItem(itemId)
        }
        val cleanNames = tagNames
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        for (tagName in cleanNames) {
            val existing = tagDao.findByNameIgnoreCase(tagName)
            val tagId = if (existing != null) {
                existing.id
            } else {
                val newId = UUID.randomUUID().toString()
                tagDao.insertIgnore(
                    TagEntity(
                        id = newId,
                        name = tagName,
                        colorHex = null,
                        createdAt = now
                    )
                )
                tagDao.findByNameIgnoreCase(tagName)?.id ?: newId
            }
            tagDao.insertCrossRef(ItemTagCrossRefEntity(itemId = itemId, tagId = tagId))
        }
    }
}
