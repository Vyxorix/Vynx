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
import com.vyxorix.vynx.core.database.entity.VaultItemEntity
import kotlinx.coroutines.flow.Flow

/**
 * Low-level DAO for encrypted [VaultItemEntity] records.
 * Applications MUST access Vault items strictly through authenticated [VaultRepository].
 */
@Dao
interface VaultDao {

    @Query("SELECT * FROM vault_items ORDER BY pinned DESC, updated_at DESC")
    fun observeAllEncrypted(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items ORDER BY pinned DESC, updated_at DESC")
    suspend fun getAllEncryptedSnapshot(): List<VaultItemEntity>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getEncryptedById(id: String): VaultItemEntity?

    @Query("SELECT COUNT(*) FROM vault_items")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(item: VaultItemEntity)

    @Query("UPDATE vault_items SET pinned = :pinned, updated_at = :now WHERE id = :id")
    suspend fun updatePinned(id: String, pinned: Boolean, now: Long)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vault_items")
    suspend fun deleteAll()
}
