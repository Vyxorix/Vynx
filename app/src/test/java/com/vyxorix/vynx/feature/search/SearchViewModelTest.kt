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

package com.vyxorix.vynx.feature.search

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.data.repository.SearchRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.SearchCollectionFilter
import com.vyxorix.vynx.domain.model.SearchContentTypeFilter
import com.vyxorix.vynx.feature.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SearchViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var database: VynxDatabase
    private lateinit var orgRepository: WorkspaceOrganizationRepositoryImpl
    private lateinit var searchRepository: SearchRepositoryImpl
    private var nowMillis: Long = 10_000L

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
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
        Dispatchers.resetMain()
    }

    @Test
    fun searchFiltersHistoryAndPrivacyToggleWorkThroughViewModel() = runTest {
        val prefsRepo = FakeUserPreferencesRepository()
        val col = orgRepository.saveCollection(null, "Work", "", null, null, null, false, false)
        val noteId = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Release Notes",
            content = "Kotlin search integration",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.MARKDOWN,
            languageLabel = null,
            collectionId = col.id,
            tagNames = listOf("release")
        )
        orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Helper Snippet",
            content = "fun helper() = Unit",
            contentType = ContentType.CODE_SNIPPET,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = "Kotlin",
            collectionId = col.id,
            tagNames = listOf("code")
        )

        val viewModel = SearchViewModel(
            searchRepository = searchRepository,
            preferencesRepository = prefsRepo,
            debounceMillis = 0L
        )
        val collectJob = launch(testDispatcher) { viewModel.uiState.collect {} }

        // Type query and check matching results + collections
        viewModel.updateQuery("Work")
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000L) {
                viewModel.uiState.first {
                    it.results.items.size == 2 && it.results.matchingCollections.any { c -> c.id == col.id }
                }
            }
        }

        // Apply content type filter
        viewModel.updateQuery("Kotlin")
        viewModel.selectContentTypeFilter(SearchContentTypeFilter.NOTES)
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000L) {
                viewModel.uiState.first {
                    it.results.items.map { hit -> hit.entry.item.id } == listOf(noteId)
                }
            }
        }

        // Submit saves history when enabled
        nowMillis = 20_000L
        viewModel.submitSearch()
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000L) {
                viewModel.uiState.first { state ->
                    state.recentSearches.any { it.query == "Kotlin" }
                }
            }
        }

        // Disabling searchHistoryEnabled blocks further recordings
        prefsRepo.setSearchHistoryEnabled(false)
        viewModel.updateQuery("BlockedQuery")
        viewModel.submitSearch()
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000L) {
                viewModel.uiState.first { !it.searchHistoryEnabled }
            }
        }
        assertFalse(viewModel.uiState.value.recentSearches.any { it.query == "BlockedQuery" })

        // Filter by matched collection clears query and scopes results
        viewModel.filterByMatchedCollection(col.id)
        assertEquals("", viewModel.uiState.value.query)
        assertEquals(SearchCollectionFilter.Specific(col.id), viewModel.uiState.value.collectionFilter)

        // Clear history removes saved entries
        viewModel.clearSearchHistory()
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000L) {
                viewModel.uiState.first { it.recentSearches.isEmpty() }
            }
        }
        assertTrue(viewModel.uiState.value.recentSearches.isEmpty())

        collectJob.cancel()
    }
}
