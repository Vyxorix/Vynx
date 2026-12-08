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
 * Local recent search history entry keyed case-insensitively by [normalizedQuery].
 */
@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["searched_at"])
    ]
)
data class SearchHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "normalized_query")
    val normalizedQuery: String,
    val query: String,
    @ColumnInfo(name = "searched_at")
    val searchedAt: Long
)
