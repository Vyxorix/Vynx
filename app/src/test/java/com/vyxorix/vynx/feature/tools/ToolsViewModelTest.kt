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

package com.vyxorix.vynx.feature.tools

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.OrganizationFilter
import com.vyxorix.vynx.domain.tools.RegexTestResult
import com.vyxorix.vynx.domain.tools.ToolkitTool
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ToolsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var database: VynxDatabase
    private lateinit var orgRepository: WorkspaceOrganizationRepositoryImpl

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
        orgRepository = WorkspaceOrganizationRepositoryImpl(database, TimeProvider { 10_000L })
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun transformsPreserveInputUntilAppliedAndSavePersistsToWorkspace() = runTest {
        val viewModel = ToolsViewModel(orgRepository, testDispatchers)
        val collectJob = launch(testDispatcher) { viewModel.uiState.collect {} }

        // Select JSON tool and format valid JSON -> input must remain unchanged
        viewModel.selectTool(ToolkitTool.JSON)
        val rawJson = """{"a":1,"b":2}"""
        viewModel.updateInputText(rawJson)
        viewModel.formatJson()

        assertEquals(rawJson, viewModel.uiState.value.inputText)
        assertTrue(viewModel.uiState.value.outputText.contains("\n"))

        // Explicit Apply moves output into input and clears output
        viewModel.applyOutputToInput()
        assertTrue(viewModel.uiState.value.inputText.contains("\n"))
        assertEquals("", viewModel.uiState.value.outputText)

        // Invalid Base64 reports error and preserves input
        viewModel.selectTool(ToolkitTool.BASE64)
        viewModel.updateInputText("not!valid!base64")
        viewModel.base64Decode()
        assertEquals("not!valid!base64", viewModel.uiState.value.inputText)
        assertNotNull(viewModel.uiState.value.errorMessage)

        // Save SHA-256 output to workspace persists in Room
        viewModel.selectTool(ToolkitTool.SHA256)
        viewModel.updateInputText("abc")
        viewModel.computeSha256()
        val defaults = viewModel.defaultSavePayload()
        assertNotNull(defaults)
        viewModel.saveResultToWorkspace(
            title = "ABC Digest",
            content = defaults!!.content,
            contentType = defaults.contentType,
            contentFormat = defaults.contentFormat,
            languageLabel = defaults.languageLabel,
            collectionId = null,
            tagNames = listOf("hash")
        )

        val savedEntries = orgRepository.observeEntries(filter = OrganizationFilter.NOTES).first()
        assertEquals(1, savedEntries.size)
        assertEquals("ABC Digest", savedEntries.first().item.title)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            savedEntries.first().item.textContent
        )
        assertEquals(ContentType.NOTE, savedEntries.first().item.contentType)

        // Live Counter and Regex evaluation through ViewModel
        viewModel.selectTool(ToolkitTool.COUNTER)
        viewModel.updateInputText("one two three")
        assertEquals(3, viewModel.uiState.value.textMetrics.words)

        viewModel.selectTool(ToolkitTool.REGEX)
        viewModel.updateRegexPattern("\\b\\w{3}\\b")
        val regexResult = viewModel.uiState.value.regexResult as RegexTestResult.Valid
        assertEquals(2, regexResult.totalMatches)

        collectJob.cancel()
    }
}
