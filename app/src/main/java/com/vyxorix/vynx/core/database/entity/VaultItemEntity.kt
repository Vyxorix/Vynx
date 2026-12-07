package com.vyxorix.vynx.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Encrypted Room entity for Private Vault records.
 *
 * All sensitive fields (title, body, content type, URL, file name, MIME type, attachment path,
 * checksum) are serialized and encrypted with AES-256-GCM inside [encryptedPayload], bound to
 * [id] as Additional Authenticated Data (`AAD`). Zero Vault plaintexts are stored in SQLite.
 */
@Entity(
    tableName = "vault_items",
    indices = [
        Index(value = ["updated_at"])
    ]
)
data class VaultItemEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "encrypted_payload", typeAffinity = ColumnInfo.BLOB)
    val encryptedPayload: ByteArray,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "last_accessed_at")
    val lastAccessedAt: Long,
    val pinned: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VaultItemEntity) return false
        return id == other.id &&
            encryptedPayload.contentEquals(other.encryptedPayload) &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt &&
            lastAccessedAt == other.lastAccessedAt &&
            pinned == other.pinned
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + lastAccessedAt.hashCode()
        result = 31 * result + pinned.hashCode()
        return result
    }
}
