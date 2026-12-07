package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity tracking file attachments linked to ordinary workspace [ContentItemEntity] items.
 * Stored files reside in private `filesDir/workspace_attachments/` keyed by [blobFileName].
 */
@Entity(
    tableName = "workspace_attachments",
    foreignKeys = [
        ForeignKey(
            entity = ContentItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["item_id"])
    ]
)
data class AttachmentEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "blob_file_name")
    val blobFileName: String,
    @ColumnInfo(name = "original_file_name")
    val originalFileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "checksum_sha256")
    val checksumSha256: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
