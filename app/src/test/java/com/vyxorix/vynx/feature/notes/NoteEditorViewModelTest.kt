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

package com.vyxorix.vynx.feature.notes

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.data.repository.ClipboardRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.OrganizationFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NoteEditorViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var database: VynxDatabase
    private lateinit var organizationRepository: WorkspaceOrganizationRepositoryImpl
    private lateinit var clipboardRepository: ClipboardRepositoryImpl

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val time = TimeProvider { 100_000L }
        organizationRepository = WorkspaceOrganizationRepositoryImpl(database, time)
        clipboardRepository = ClipboardRepositoryImpl(database, time)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun flushAutosavePersistsNoteAndCodeMetadataImmediately() = runTest {
        val viewModel = NoteEditorViewModel(
            initialItemId = null,
            initialContentType = ContentType.CODE_SNIPPET,
            initialCollectionId = null,
            organizationRepository = organizationRepository,
            clipboardRepository = clipboardRepository
        )

        viewModel.updateTitle("Helper")
        viewModel.updateLanguage("Python")
        viewModel.updateContent("def hello():\n    return 'world'")
        viewModel.updateTagsInput("python, util")
        viewModel.flushAutosave()

        val savedList = withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000) {
                organizationRepository.observeEntries(filter = OrganizationFilter.SNIPPETS)
                    .first { it.isNotEmpty() }
            }
        }
        assertEquals(1, savedList.size)
        val saved = savedList.first()
        assertNotNull(saved.item.id)
        assertEquals("Helper", saved.item.title)
        assertEquals(NoteFormat.CODE, saved.item.contentFormat)
        assertEquals("Python", saved.item.languageLabel)
        assertEquals(listOf("python", "util"), saved.tags.map { it.name })
    }
}
