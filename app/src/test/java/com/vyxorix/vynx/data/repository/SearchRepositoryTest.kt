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
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SearchCollectionFilter
import com.vyxorix.vynx.domain.model.SearchContentTypeFilter
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.model.SearchSortOrder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.system.measureTimeMillis

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchRepositoryTest {

    private lateinit var database: VynxDatabase
    private lateinit var orgRepository: WorkspaceOrganizationRepositoryImpl
    private lateinit var searchRepository: SearchRepositoryImpl
    private var nowMillis: Long = 100_000L

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val time = TimeProvider { nowMillis }
        orgRepository = WorkspaceOrganizationRepositoryImpl(database, time)
        searchRepository = SearchRepositoryImpl(database, time, testDispatchers)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun searchCoversClipboardNotesSnippetsUrlsFilesTemplatesCollectionsAndTags() = runTest {
        val colWork = orgRepository.saveCollection(
            id = null,
            name = "Backend Engineering",
            description = "API specs",
            parentId = null,
            colorHex = null,
            iconName = "code",
            pinned = false,
            favorite = false
        )

        val noteId = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Offline Architecture",
            content = "Local Room persistence guide",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.MARKDOWN,
            languageLabel = null,
            collectionId = colWork.id,
            tagNames = listOf("android", "sql")
        )

        val snippetId = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Flow Debounce Helper",
            content = "query.debounce(120L)",
            contentType = ContentType.CODE_SNIPPET,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = "Kotlin",
            collectionId = colWork.id,
            tagNames = listOf("kotlin")
        )

        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "url-1",
                title = "VYNX Website",
                contentType = ContentType.URL,
                textContent = "https://vyxorix.example.org/vynx",
                source = "share_sheet",
                collectionId = null,
                createdAt = 10L,
                updatedAt = 10L,
                lastAccessedAt = 10L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        )

        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "file-1",
                title = "release-checklist.pdf",
                contentType = ContentType.DOCUMENT,
                textContent = "application/pdf 142KB",
                source = "document_picker",
                collectionId = null,
                createdAt = 11L,
                updatedAt = 11L,
                lastAccessedAt = 11L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        )

        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "tpl-1",
                title = "Bug Report Template",
                contentType = ContentType.TEMPLATE,
                textContent = "## Steps to reproduce",
                source = "template",
                collectionId = null,
                createdAt = 12L,
                updatedAt = 12L,
                lastAccessedAt = 12L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        )

        // Collection name match
        val byCollection = searchRepository.searchOnce(SearchQueryRequest(query = "Backend"))
        assertTrue(byCollection.matchingCollections.any { it.id == colWork.id })
        assertEquals(setOf(noteId, snippetId), byCollection.items.map { it.entry.item.id }.toSet())

        // Tag match
        val byTag = searchRepository.searchOnce(SearchQueryRequest(query = "sql"))
        assertEquals(listOf(noteId), byTag.items.map { it.entry.item.id })

        // URL match & substring match
        val byUrl = searchRepository.searchOnce(SearchQueryRequest(query = "vyxorix.example"))
        assertEquals(listOf("url-1"), byUrl.items.map { it.entry.item.id })

        // File metadata match
        val byFile = searchRepository.searchOnce(SearchQueryRequest(query = "checklist.pdf"))
        assertEquals(listOf("file-1"), byFile.items.map { it.entry.item.id })

        // Template match
        val byTemplate = searchRepository.searchOnce(SearchQueryRequest(query = "reproduce"))
        assertEquals(listOf("tpl-1"), byTemplate.items.map { it.entry.item.id })
    }

    @Test
    fun combinedFiltersAndSortingWorkAccurately() = runTest {
        val colA = orgRepository.saveCollection(null, "Alpha", "", null, null, null, false, false)
        val colB = orgRepository.saveCollection(null, "Beta", "", null, null, null, false, false)

        nowMillis = 1_000L
        val id1 = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Zebra Guide",
            content = "Shared topic keyword",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = colA.id,
            tagNames = listOf("core", "docs")
        )

        nowMillis = 2_000L
        val id2 = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Topic Keyword",
            content = "Exact title should rank first for relevance",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = colA.id,
            tagNames = listOf("core")
        )

        nowMillis = 3_000L
        orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Topic Snippet",
            content = "Shared topic keyword",
            contentType = ContentType.CODE_SNIPPET,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = "Kotlin",
            collectionId = colB.id,
            tagNames = listOf("core")
        )

        val coreTag = orgRepository.observeTagSummaries().first().first { it.tag.name == "core" }.tag

        // Combined ContentType + Collection + Tag filter
        val filtered = searchRepository.searchOnce(
            SearchQueryRequest(
                query = "topic keyword",
                contentTypeFilter = SearchContentTypeFilter.NOTES,
                collectionFilter = SearchCollectionFilter.Specific(colA.id),
                tagId = coreTag.id,
                sortOrder = SearchSortOrder.RELEVANCE
            )
        )
        assertEquals(listOf(id2, id1), filtered.items.map { it.entry.item.id })

        // Title ASC sort
        val titleSorted = searchRepository.searchOnce(
            SearchQueryRequest(
                query = "topic keyword",
                contentTypeFilter = SearchContentTypeFilter.NOTES,
                collectionFilter = SearchCollectionFilter.Specific(colA.id),
                sortOrder = SearchSortOrder.TITLE_ASC
            )
        )
        assertEquals(listOf(id2, id1), titleSorted.items.map { it.entry.item.id })

        // Updated DESC sort
        val updatedSorted = searchRepository.searchOnce(
            SearchQueryRequest(
                query = "",
                collectionFilter = SearchCollectionFilter.Specific(colA.id),
                sortOrder = SearchSortOrder.UPDATED_DESC
            )
        )
        assertEquals(listOf(id2, id1), updatedSorted.items.map { it.entry.item.id })
    }

    @Test
    fun indexRemainsConsistentAfterEditMoveTagRenameTrashAndRestore() = runTest {
        val col1 = orgRepository.saveCollection(null, "Inbox", "", null, null, null, false, false)
        val col2 = orgRepository.saveCollection(null, "Projects", "", null, null, null, false, false)

        val itemId = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Initial Draft",
            content = "Old unique phrase",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = col1.id,
            tagNames = listOf("drafttag")
        )

        assertEquals(listOf(itemId), searchRepository.searchOnce(SearchQueryRequest(query = "Old unique")).items.map { it.entry.item.id })

        // Edit content
        orgRepository.saveNoteOrSnippet(
            id = itemId,
            title = "Updated Plan",
            content = "Fresh milestone content",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = col1.id,
            tagNames = listOf("drafttag")
        )
        assertTrue(searchRepository.searchOnce(SearchQueryRequest(query = "Old unique")).items.isEmpty())
        assertEquals(listOf(itemId), searchRepository.searchOnce(SearchQueryRequest(query = "Fresh milestone")).items.map { it.entry.item.id })

        // Move collection & rename collection + tag
        orgRepository.moveItemsToCollection(listOf(itemId), col2.id)
        val tag = orgRepository.observeTagSummaries().first().first { it.tag.name == "drafttag" }.tag
        orgRepository.renameTag(tag.id, "renamedtag")

        assertEquals(
            listOf(itemId),
            searchRepository.searchOnce(
                SearchQueryRequest(
                    query = "renamedtag",
                    collectionFilter = SearchCollectionFilter.Specific(col2.id)
                )
            ).items.map { it.entry.item.id }
        )

        // Move to Trash -> hidden from search
        orgRepository.bulkMoveToTrash(listOf(itemId))
        assertTrue(searchRepository.searchOnce(SearchQueryRequest(query = "Fresh milestone")).items.isEmpty())

        // Restore from Trash -> visible again in FTS & metadata search
        orgRepository.restoreFromTrash(itemId)
        assertEquals(
            listOf(itemId),
            searchRepository.searchOnce(SearchQueryRequest(query = "Fresh milestone")).items.map { it.entry.item.id }
        )
    }

    @Test
    fun vaultContentNeverLeaksThroughFtsSubstringOrFilteredBrowse() = runTest {
        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "std-public",
                title = "Public Secret Reference",
                contentType = ContentType.NOTE,
                textContent = "Ordinary workspace note",
                source = "manual",
                collectionId = null,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        )
        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "vault-secret",
                title = "Private Bank Seed",
                contentType = ContentType.NOTE,
                textContent = "ultrasecretvaulttoken123",
                source = "vault",
                collectionId = null,
                createdAt = 2L,
                updatedAt = 2L,
                lastAccessedAt = 2L,
                pinned = true,
                favorite = true,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.VAULT
            )
        )

        // Exact token match attempt
        val ftsHit = searchRepository.searchOnce(SearchQueryRequest(query = "ultrasecretvaulttoken123"))
        assertTrue(ftsHit.items.isEmpty())

        // Substring match attempt
        val subHit = searchRepository.searchOnce(SearchQueryRequest(query = "Bank Seed"))
        assertTrue(subHit.items.isEmpty())

        // Filter browse without text query
        val browseNotes = searchRepository.searchOnce(
            SearchQueryRequest(query = "", contentTypeFilter = SearchContentTypeFilter.NOTES)
        )
        assertEquals(listOf("std-public"), browseNotes.items.map { it.entry.item.id })
        assertFalse(browseNotes.items.any { it.entry.item.protectionScope == ProtectionScope.VAULT })
    }

    @Test
    fun punctuationAndSpecialQueriesDoNotCrashFtsAndHistoryPersistsSafely() = runTest {
        database.contentItemDao().upsert(
            ContentItemEntity(
                id = "sym-1",
                title = "Lambda Syntax",
                contentType = ContentType.CODE_SNIPPET,
                textContent = "val fn = { x: Int -> x * 2 }",
                source = "manual",
                collectionId = null,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        )

        val arrowHit = searchRepository.searchOnce(SearchQueryRequest(query = "->"))
        assertEquals(listOf("sym-1"), arrowHit.items.map { it.entry.item.id })

        val quotesHit = searchRepository.searchOnce(SearchQueryRequest(query = "\"Lambda\" *"))
        assertEquals(listOf("sym-1"), quotesHit.items.map { it.entry.item.id })

        // History deduplication & clearing
        nowMillis = 100L
        searchRepository.recordSearchQuery("Kotlin")
        nowMillis = 200L
        searchRepository.recordSearchQuery("Room")
        nowMillis = 300L
        searchRepository.recordSearchQuery("kotlin") // updates timestamp without duplicate

        val history = searchRepository.observeRecentSearches().first()
        assertEquals(listOf("kotlin", "Room"), history.map { it.query })

        searchRepository.removeSearchHistoryItem("Room")
        assertEquals(listOf("kotlin"), searchRepository.observeRecentSearches().first().map { it.query })

        searchRepository.clearSearchHistory()
        assertTrue(searchRepository.observeRecentSearches().first().isEmpty())
    }

    @Test
    fun searchPerformanceRemainsFastAcrossLargeDataset() = runTest {
        val items = (1..2500).map { index ->
            ContentItemEntity(
                id = "perf-$index",
                title = if (index % 500 == 0) "Benchmark Needle $index" else "Standard Workspace Item $index",
                contentType = if (index % 2 == 0) ContentType.NOTE else ContentType.CLIPBOARD,
                textContent = "Generated productivity payload number $index for local full text index check.",
                source = "manual",
                collectionId = null,
                createdAt = index.toLong(),
                updatedAt = index.toLong(),
                lastAccessedAt = index.toLong(),
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = null,
                protectionScope = ProtectionScope.STANDARD
            )
        }
        items.forEach { database.contentItemDao().upsert(it) }

        var hitCount = 0
        val elapsedMs = measureTimeMillis {
            val result = searchRepository.searchOnce(SearchQueryRequest(query = "Benchmark Needle"))
            hitCount = result.items.size
        }

        assertEquals(5, hitCount)
        assertTrue("Expected fast indexed search, took ${elapsedMs}ms", elapsedMs < 2_000L)
    }
}
