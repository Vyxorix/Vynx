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
