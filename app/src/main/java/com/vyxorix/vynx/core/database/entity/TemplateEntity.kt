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
