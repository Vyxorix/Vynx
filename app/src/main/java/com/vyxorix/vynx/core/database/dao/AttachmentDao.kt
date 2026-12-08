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
