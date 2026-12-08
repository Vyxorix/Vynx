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

package com.vyxorix.vynx.feature.clipboard

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.data.repository.ClipboardRepositoryImpl
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.feature.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ClipboardViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var database: VynxDatabase
    private lateinit var repository: ClipboardRepositoryImpl
    private var nowMillis: Long = 50_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ClipboardRepositoryImpl(
            database = database,
            timeProvider = { nowMillis }
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun captureFilterPinAndTrashEventsWorkThroughViewModel() = runTest {
        val prefsRepo = FakeUserPreferencesRepository()
        val viewModel = ClipboardViewModel(repository, prefsRepo)

        val stateJob = launch(testDispatcher) { viewModel.uiState.collect {} }

        viewModel.captureText(
            text = "First snippet",
            title = "Snippet A",
            source = CaptureSource.MANUAL,
            collectionId = null,
            tagNames = listOf("work")
        )
        nowMillis += 1_000L
        viewModel.captureText(
            text = "Second snippet",
            title = "Snippet B",
            source = CaptureSource.CLIPBOARD,
            collectionId = null,
            tagNames = listOf("personal")
        )

        val ready = awaitReal {
            viewModel.uiState.first { !it.isLoading && it.entries.size == 2 }
        }
        assertEquals(2, ready.entries.size)

        // Filter by query
        viewModel.updateSearchQuery("First")
        val filtered = awaitReal {
            viewModel.uiState.first { it.entries.size == 1 }
        }
        assertEquals("Snippet A", filtered.entries.first().item.title)

        // Clear query and test Pin filter
        viewModel.updateSearchQuery("")
        val allEntries = awaitReal {
            viewModel.uiState.first { it.entries.size == 2 }
        }
        val target = allEntries.entries.first()
        viewModel.togglePinned(target)
        viewModel.selectFilter(ClipboardFilter.PINNED)
        val pinned = awaitReal {
            viewModel.uiState.first { it.selectedFilter == ClipboardFilter.PINNED && it.entries.size == 1 }
        }
        assertEquals(target.item.id, pinned.entries.first().item.id)

        // Move to Trash emits Undo event asynchronously after Room finishes
        val trashEventDeferred = async(testDispatcher, start = CoroutineStart.UNDISPATCHED) {
            viewModel.events.first {
                it is ClipboardUiEvent.ShowMessage && it.undoTrashItemId == target.item.id
            }
        }
        viewModel.moveToTrash(pinned.entries.first())
        val trashEvent = awaitReal { trashEventDeferred.await() } as ClipboardUiEvent.ShowMessage
        assertEquals(target.item.id, trashEvent.undoTrashItemId)

        stateJob.cancel()
    }

    private suspend fun <T> awaitReal(block: suspend () -> T): T =
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000) {
                block()
            }
        }
}
