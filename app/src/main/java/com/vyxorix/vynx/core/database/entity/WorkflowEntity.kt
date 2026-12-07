package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity persisting a named, ordered sequence of local text transformations.
 */
@Entity(
    tableName = "workflows",
    indices = [
        Index(value = ["updated_at"])
    ]
)
data class WorkflowEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    @ColumnInfo(name = "serialized_steps")
    val serializedSteps: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    val pinned: Boolean
)
