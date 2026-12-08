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

package com.vyxorix.vynx.data.repository

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.domain.model.CollectionDeleteStrategy
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.OrganizationFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WorkspaceOrganizationRepositoryTest {

    private lateinit var database: VynxDatabase
    private lateinit var repository: WorkspaceOrganizationRepositoryImpl
    private var nowMillis: Long = 10_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = WorkspaceOrganizationRepositoryImpl(database, TimeProvider { nowMillis })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun noteAndSnippetCrudUpdatesInPlaceWithoutDuplicating() = runTest {
        val folder = repository.saveCollection(
            id = null,
            name = "Engineering",
            description = "Notes & code",
            parentId = null,
            colorHex = 0xFFFFB020L,
            iconName = "code",
            pinned = true,
            favorite = true
        )

        val noteId = repository.saveNoteOrSnippet(
            id = null,
            title = "",
            content = "# Design Doc\nInitial content",
            contentType = ContentType.MARKDOWN,
            contentFormat = NoteFormat.MARKDOWN,
            languageLabel = null,
            collectionId = folder.id,
            tagNames = listOf("arch", "v1")
        )

        nowMillis += 1_000L
        // Autosave update in-place with same ID
        val updatedId = repository.saveNoteOrSnippet(
            id = noteId,
            title = "Final Design Doc",
            content = "# Design Doc\nUpdated content",
            contentType = ContentType.CODE_SNIPPET,
            contentFormat = NoteFormat.CODE,
            languageLabel = "Kotlin",
            collectionId = folder.id,
            tagNames = listOf("kotlin")
        )
        assertEquals(noteId, updatedId)

        val entries = repository.observeEntries(collectionId = folder.id).first()
        assertEquals(1, entries.size)
        assertEquals("Final Design Doc", entries.first().item.title)
        assertEquals(NoteFormat.CODE, entries.first().item.contentFormat)
        assertEquals("Kotlin", entries.first().item.languageLabel)
        assertEquals(listOf("kotlin"), entries.first().tags.map { it.name })
    }

    @Test
    fun nestedCollectionDeletionFollowsExplicitStrategyWithoutSilentDataLoss() = runTest {
        val root = repository.saveCollection(null, "Root", "", null, null, null, false, false)
        val child = repository.saveCollection(null, "Child", "", root.id, null, null, false, false)
        val other = repository.saveCollection(null, "Target", "", null, null, null, false, false)

        val itemId = repository.saveNoteOrSnippet(
            id = null,
            title = "Inside Root",
            content = "Important note",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = root.id,
            tagNames = emptyList()
        )

        // Cycle protection prevents making root a child of child
        val updatedRoot = repository.saveCollection(root.id, "Root", "", child.id, null, null, false, false)
        assertNull(updatedRoot.parentId)

        // Delete root choosing MoveItemsToCollection(other)
        repository.deleteCollectionSafely(
            collectionId = root.id,
            strategy = CollectionDeleteStrategy.MoveItemsToCollection(other.id)
        )

        val survivingItem = repository.getEntryById(itemId)
        assertNotNull(survivingItem)
        assertEquals(other.id, survivingItem?.item?.collectionId)

        // Child folder promoted cleanly to root (parentId = null)
        val summaries = repository.observeCollectionSummaries().first()
        val promotedChild = summaries.firstOrNull { it.collection.id == child.id }
        assertNotNull(promotedChild)
        assertNull(promotedChild?.collection?.parentId)

        // Delete target folder choosing MoveItemsToUnassigned
        repository.deleteCollectionSafely(
            collectionId = other.id,
            strategy = CollectionDeleteStrategy.MoveItemsToUnassigned
        )
        val unassigned = repository.observeEntries(filter = OrganizationFilter.UNASSIGNED).first()
        assertEquals(listOf(itemId), unassigned.map { it.item.id })
    }

    @Test
    fun bulkOperationsAndTagLifecycleWork() = runTest {
        val col = repository.saveCollection(null, "Inbox", "", null, null, null, false, false)
        val id1 = repository.saveNoteOrSnippet(null, "Note 1", "Body 1", ContentType.NOTE, NoteFormat.PLAIN, null, null, emptyList())
        val id2 = repository.saveNoteOrSnippet(null, "Note 2", "Body 2", ContentType.NOTE, NoteFormat.PLAIN, null, null, emptyList())

        repository.moveItemsToCollection(listOf(id1, id2), col.id)
        repository.addTagsToItems(listOf(id1, id2), listOf("batch"))

        val moved = repository.observeEntries(collectionId = col.id).first()
        assertEquals(2, moved.size)
        assertTrue(moved.all { entry -> entry.tags.any { it.name == "batch" } })

        val tagId = moved.first().tags.first().id
        assertTrue(repository.renameTag(tagId, "priority"))
        assertFalse(repository.renameTag(tagId, "  "))

        repository.bulkMoveToTrash(listOf(id1, id2))
        assertEquals(0, repository.observeEntries(filter = OrganizationFilter.ALL).first().size)
        assertEquals(2, repository.observeEntries(filter = OrganizationFilter.TRASH).first().size)
    }
}
