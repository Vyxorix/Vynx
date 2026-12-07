package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope

/**
 * Foundational Room entity for VYNX content items.
 * Deleting a collection sets collection_id to NULL so items are never silently lost.
 */
@Entity(
    tableName = "content_items",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["collection_id"]),
        Index(value = ["content_type"]),
        Index(value = ["updated_at"]),
        Index(value = ["deleted_at"]),
        Index(value = ["protection_scope"]),
        Index(value = ["protection_scope", "deleted_at", "archived", "updated_at"])
    ]
)
data class ContentItemEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    @ColumnInfo(name = "content_type")
    val contentType: ContentType,
    @ColumnInfo(name = "text_content")
    val textContent: String,
    val source: String?,
    @ColumnInfo(name = "collection_id")
    val collectionId: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "last_accessed_at")
    val lastAccessedAt: Long,
    val pinned: Boolean,
    val favorite: Boolean,
    val archived: Boolean,
    @ColumnInfo(name = "expires_at")
    val expiresAt: Long?,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long?,
    @ColumnInfo(name = "protection_scope")
    val protectionScope: ProtectionScope,
    @ColumnInfo(name = "content_format", defaultValue = "'PLAIN'")
    val contentFormat: NoteFormat = NoteFormat.PLAIN,
    @ColumnInfo(name = "language_label")
    val languageLabel: String? = null
)
