package com.vyxorix.vynx.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vyxorix.vynx.core.database.entity.AttachmentEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for ordinary workspace file attachments.
 */
@Dao
interface AttachmentDao {

    @Query("SELECT * FROM workspace_attachments WHERE item_id = :itemId ORDER BY created_at ASC")
    fun observeForItem(itemId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM workspace_attachments WHERE item_id = :itemId ORDER BY created_at ASC")
    suspend fun getForItem(itemId: String): List<AttachmentEntity>

    @Query("SELECT * FROM workspace_attachments ORDER BY created_at ASC")
    suspend fun getAllSnapshot(): List<AttachmentEntity>

    @Query("SELECT * FROM workspace_attachments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AttachmentEntity?

    @Upsert
    suspend fun upsert(attachment: AttachmentEntity)

    @Query("DELETE FROM workspace_attachments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM workspace_attachments WHERE item_id = :itemId")
    suspend fun deleteForItem(itemId: String)
}
