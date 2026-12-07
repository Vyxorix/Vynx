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
