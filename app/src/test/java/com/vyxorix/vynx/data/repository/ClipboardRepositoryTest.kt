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
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.domain.model.CaptureResult
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class ClipboardRepositoryTest {

    private lateinit var database: VynxDatabase
    private lateinit var repository: ClipboardRepositoryImpl
    private var nowMillis: Long = 1_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ClipboardRepositoryImpl(
            database = database,
            timeProvider = TimeProvider { nowMillis }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun captureAndDuplicateDetectionWorkPredictably() = runTest {
        val first = repository.captureText(
            text = "git status --short",
            source = CaptureSource.CLIPBOARD,
            tagNames = listOf("git", "cli")
        )
        assertTrue(first is CaptureResult.Created)
        val firstId = (first as CaptureResult.Created).itemId

        nowMillis += 5_000L
        val duplicate = repository.captureText(
            text = "git status --short",
            source = CaptureSource.SHARE_SHEET,
            tagNames = listOf("shell")
        )
        assertTrue(duplicate is CaptureResult.DuplicateUpdated)
        assertEquals(firstId, (duplicate as CaptureResult.DuplicateUpdated).itemId)

        val entries = repository.observeEntries(ClipboardFilter.ACTIVE).first()
        assertEquals(1, entries.size)
        assertEquals(listOf("cli", "git", "shell"), entries.first().tags.map { it.name })

        // Explicit allowDuplicate creates a separate entry
        nowMillis += 1_000L
        val explicitCopy = repository.captureText(
            text = "git status --short",
            allowDuplicate = true
        )
        assertTrue(explicitCopy is CaptureResult.Created)
        assertEquals(2, repository.observeEntries(ClipboardFilter.ACTIVE).first().size)
    }

    @Test
    fun editArchiveAndRecoverableTrashFlowPreserveData() = runTest {
        val col = repository.createCollection("Dev Notes")
        val created = repository.captureText(
            text = "Initial text",
            title = "Initial",
            collectionId = col.id,
            tagNames = listOf("draft")
        ) as CaptureResult.Created

        val updated = repository.updateEntry(
            id = created.itemId,
            title = "Updated Title",
            textContent = "Updated body",
            collectionId = col.id,
            tagNames = listOf("final", "kotlin")
        )
        assertTrue(updated)

        val loaded = repository.getEntryById(created.itemId)
        assertNotNull(loaded)
        assertEquals("Updated Title", loaded?.item?.title)
        assertEquals("Updated body", loaded?.item?.textContent)
        assertEquals(listOf("final", "kotlin"), loaded?.tags?.map { it.name })

        // Archive and unarchive
        repository.setArchived(created.itemId, true)
        assertEquals(0, repository.observeEntries(ClipboardFilter.ACTIVE).first().size)
        assertEquals(1, repository.observeEntries(ClipboardFilter.ARCHIVED).first().size)

        repository.setArchived(created.itemId, false)
        assertEquals(1, repository.observeEntries(ClipboardFilter.ACTIVE).first().size)

        // Move to Trash and restore
        repository.moveToTrash(created.itemId)
        assertEquals(0, repository.observeEntries(ClipboardFilter.ACTIVE).first().size)
        assertEquals(1, repository.observeEntries(ClipboardFilter.TRASH).first().size)

        repository.restoreFromTrash(created.itemId)
        assertEquals(1, repository.observeEntries(ClipboardFilter.ACTIVE).first().size)
        assertEquals(0, repository.observeEntries(ClipboardFilter.TRASH).first().size)

        // Permanent deletion
        repository.moveToTrash(created.itemId)
        assertEquals(1, repository.emptyTrash())
        assertNull(repository.getEntryById(created.itemId))
    }

    @Test
    fun retentionMovesExpiredUnpinnedItemsToTrashWhileKeepingPinned() = runTest {
        val unpinned = repository.captureText(
            text = "Temporary clip",
            retentionDays = 7
        ) as CaptureResult.Created

        val pinned = repository.captureText(
            text = "Important clip",
            retentionDays = 7
        ) as CaptureResult.Created
        repository.setPinned(pinned.itemId, pinned = true, retentionDays = 7)

        // Advance time by 8 days
        nowMillis += 8L * 86_400_000L
        val expiredCount = repository.applyRetentionPolicy(retentionDays = 7)
        assertEquals(1, expiredCount)

        val active = repository.observeEntries(ClipboardFilter.ACTIVE).first()
        assertEquals(listOf(pinned.itemId), active.map { it.item.id })

        val trashed = repository.observeEntries(ClipboardFilter.TRASH).first()
        assertEquals(listOf(unpinned.itemId), trashed.map { it.item.id })
    }

    @Test
    fun searchMatchesTagsAndExcludesVaultItems() = runTest {
        repository.captureText(
            text = "https://kotlinlang.org",
            title = "Kotlin Docs",
            tagNames = listOf("reference", "100%_safe")
        )
        database.contentItemDao().insert(
            ContentItemEntity(
                id = "vault-clip",
                title = "Kotlin Vault Secret",
                contentType = ContentType.CLIPBOARD,
                textContent = "secret token",
                source = "vault",
                collectionId = null,
                createdAt = nowMillis,
                updatedAt = nowMillis,
                lastAccessedAt = nowMillis,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.VAULT
            )
        )

        val byTitle = repository.searchActiveEntries("kotlin")
        assertEquals(1, byTitle.size)
        assertEquals("Kotlin Docs", byTitle.first().item.title)

        val byWildcardChar = repository.searchActiveEntries("100%")
        assertEquals(1, byWildcardChar.size)

        val vaultLeakCheck = repository.searchActiveEntries("secret")
        assertEquals(0, vaultLeakCheck.size)
    }

    @Test
    fun deletingCollectionKeepsClipboardItemsIntact() = runTest {
        val col = repository.createCollection("Temporary")
        val item = repository.captureText(
            text = "Keep me safe",
            collectionId = col.id
        ) as CaptureResult.Created

        database.collectionDao().deleteById(col.id)

        val surviving = repository.getEntryById(item.itemId)
        assertNotNull(surviving)
        assertNull(surviving?.item?.collectionId)
    }

    @Test
    fun sqlObserveEntriesFiltersSortsAndHandlesFtsQueriesSafely() = runTest {
        val workCol = repository.createCollection("Work")
        val a = repository.captureText(
            text = "Alpha command git commit",
            title = "Zeta Title",
            collectionId = workCol.id,
            tagNames = listOf("git")
        ) as CaptureResult.Created
        nowMillis += 1_000L
        val b = repository.captureText(
            text = "Beta command 100% safe",
            title = "Alpha Title",
            tagNames = listOf("ops", "100%_tag")
        ) as CaptureResult.Created
        repository.setPinned(b.itemId, pinned = true, retentionDays = 30)
        repository.setFavorite(a.itemId, favorite = true)

        // Pinned items sort first in ACTIVE even when sorting by title ascending
        val activeTitleAsc = repository.observeEntries(
            filter = ClipboardFilter.ACTIVE,
            sortOrder = SortOrder.TITLE_ASC
        ).first()
        assertEquals(listOf(b.itemId, a.itemId), activeTitleAsc.map { it.item.id })

        // Collection and tag SQL filters
        val byCol = repository.observeEntries(
            filter = ClipboardFilter.ACTIVE,
            collectionId = workCol.id
        ).first()
        assertEquals(listOf(a.itemId), byCol.map { it.item.id })

        val gitTagId = repository.observeTags().first().first { it.name == "git" }.id
        val byTag = repository.observeEntries(
            filter = ClipboardFilter.ACTIVE,
            tagId = gitTagId
        ).first()
        assertEquals(listOf(a.itemId), byTag.map { it.item.id })

        // Favorites filter
        val favs = repository.observeEntries(filter = ClipboardFilter.FAVORITES).first()
        assertEquals(listOf(a.itemId), favs.map { it.item.id })

        // FTS4 search with quotes and punctuation never crashes
        val ftsQuoted = repository.observeEntries(
            filter = ClipboardFilter.ACTIVE,
            query = "\"git\" commit"
        ).first()
        assertEquals(listOf(a.itemId), ftsQuoted.map { it.item.id })

        val punctuationOnly = repository.observeEntries(
            filter = ClipboardFilter.ACTIVE,
            query = "100%"
        ).first()
        assertEquals(listOf(b.itemId), punctuationOnly.map { it.item.id })
    }
}
