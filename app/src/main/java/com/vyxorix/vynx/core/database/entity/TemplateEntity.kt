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

package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a reusable text template with `{{variable}}` placeholders.
 */
@Entity(
    tableName = "templates",
    indices = [
        Index(value = ["category"]),
        Index(value = ["updated_at"])
    ]
)
data class TemplateEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val content: String,
    val category: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean
)
