package com.vyxorix.clyro.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vyxorix.clyro.core.database.entity.CollectionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for workspace collections and nested folders.
 */
@Dao
interface CollectionDao {

    @Query("SELECT COUNT(*) FROM collections")
    fun observeCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM collections
        WHERE favorite = 1
        ORDER BY pinned DESC, sort_order ASC, name ASC
        LIMIT :limit
        """
    )
    fun observeFavoriteCollections(limit: Int): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY pinned DESC, sort_order ASC, name ASC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY sort_order ASC, name ASC")
    suspend fun getAllSnapshot(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CollectionEntity?

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM collections")
    suspend fun getMaxSortOrder(): Int

    @Upsert
    suspend fun upsert(collection: CollectionEntity)

    @Query("UPDATE collections SET parent_id = :newParentId, updated_at = :now WHERE parent_id = :oldParentId")
    suspend fun reparentChildren(oldParentId: String, newParentId: String?, now: Long)

    @Query("UPDATE collections SET sort_order = :sortOrder, updated_at = :now WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int, now: Long)

    @Query("UPDATE collections SET pinned = :pinned, updated_at = :now WHERE id = :id")
    suspend fun updatePinned(id: String, pinned: Boolean, now: Long)

    @Query("UPDATE collections SET favorite = :favorite, updated_at = :now WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean, now: Long)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM collections")
    suspend fun deleteAll()
}
