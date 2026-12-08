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

package com.vyxorix.vynx.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.ProtectionScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VynxDatabaseTest {

    private lateinit var database: VynxDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun ordinaryQueriesExcludeVaultAndDeletedItems() = runTest {
        val itemDao = database.contentItemDao()

        itemDao.upsert(sampleItem(id = "std-1", title = "Public Note", scope = ProtectionScope.STANDARD, pinned = true))
        itemDao.upsert(sampleItem(id = "vault-1", title = "Secret Key", scope = ProtectionScope.VAULT, pinned = true))
        itemDao.upsert(sampleItem(id = "trash-1", title = "Trashed", scope = ProtectionScope.STANDARD, deletedAt = 100L))

        assertEquals(1, itemDao.observeActiveCount().first())
        val pinned = itemDao.observePinnedItems(10).first()
        assertEquals(listOf("std-1"), pinned.map { it.id })
        val recent = itemDao.observeRecentItems(10).first()
        assertEquals(listOf("std-1"), recent.map { it.id })
    }

    @Test
    fun deletingCollectionPreservesItemsWithNullCollectionId() = runTest {
        val collectionDao = database.collectionDao()
        val itemDao = database.contentItemDao()

        collectionDao.upsert(
            CollectionEntity(
                id = "col-1",
                name = "Work",
                description = "Work notes",
                parentId = null,
                createdAt = 1L,
                updatedAt = 1L,
                sortOrder = 0,
                colorHex = null,
                iconName = null,
                pinned = false,
                favorite = true
            )
        )
        itemDao.upsert(sampleItem(id = "item-1", title = "Checklist", collectionId = "col-1"))

        collectionDao.deleteById("col-1")

        assertEquals(0, collectionDao.observeCount().first())
        val surviving = itemDao.getById("item-1")
        assertNotNull(surviving)
        assertNull(surviving?.collectionId)
    }

    @Test
    fun tagsLinkToContentItemsViaCrossRef() = runTest {
        val itemDao = database.contentItemDao()
        val tagDao = database.tagDao()

        itemDao.upsert(sampleItem(id = "item-1", title = "Snippet"))
        tagDao.upsert(TagEntity(id = "tag-1", name = "kotlin", colorHex = null, createdAt = 1L))
        tagDao.insertCrossRef(ItemTagCrossRefEntity(itemId = "item-1", tagId = "tag-1"))

        assertEquals(1, tagDao.observeCount().first())
        assertEquals(listOf("tag-1"), tagDao.getTagIdsForItem("item-1"))
    }

    private fun sampleItem(
        id: String,
        title: String,
        scope: ProtectionScope = ProtectionScope.STANDARD,
        collectionId: String? = null,
        pinned: Boolean = false,
        deletedAt: Long? = null
    ) = ContentItemEntity(
        id = id,
        title = title,
        contentType = ContentType.NOTE,
        textContent = "Body for $title",
        source = "test",
        collectionId = collectionId,
        createdAt = 10L,
        updatedAt = 20L,
        lastAccessedAt = 30L,
        pinned = pinned,
        favorite = false,
        archived = false,
        expiresAt = null,
        deletedAt = deletedAt,
        protectionScope = scope
    )
}
