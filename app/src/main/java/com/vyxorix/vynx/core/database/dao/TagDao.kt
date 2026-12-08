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
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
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
