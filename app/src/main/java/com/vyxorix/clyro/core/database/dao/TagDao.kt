package com.vyxorix.clyro.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vyxorix.clyro.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.clyro.core.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for tags and item-tag associations.
 */
@Dao
interface TagDao {

    @Query("SELECT COUNT(*) FROM tags")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByNameIgnoreCase(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tag: TagEntity)

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Query("UPDATE tags SET name = :newName WHERE id = :id")
    suspend fun renameTag(id: String, newName: String)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: ItemTagCrossRefEntity)

    @Query("DELETE FROM item_tag_cross_ref WHERE item_id = :itemId")
    suspend fun deleteCrossRefsForItem(itemId: String)

    @Query("SELECT tag_id FROM item_tag_cross_ref WHERE item_id = :itemId")
    suspend fun getTagIdsForItem(itemId: String): List<String>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun getAllTagsSnapshot(): List<TagEntity>

    @Query("SELECT * FROM item_tag_cross_ref")
    suspend fun getAllCrossRefsSnapshot(): List<ItemTagCrossRefEntity>

    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}
