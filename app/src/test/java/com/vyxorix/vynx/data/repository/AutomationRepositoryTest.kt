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
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.tools.WhitespaceCleanMode
import com.vyxorix.vynx.domain.workflows.TextCaseTarget
import com.vyxorix.vynx.domain.workflows.WorkflowExecutionResult
import com.vyxorix.vynx.domain.workflows.WorkflowStep
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AutomationRepositoryTest {

    private lateinit var database: VynxDatabase
    private lateinit var automationRepository: AutomationRepositoryImpl
    private lateinit var searchRepository: SearchRepositoryImpl
    private var nowMillis: Long = 10_000L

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
        automationRepository = AutomationRepositoryImpl(database, time, testDispatchers)
        searchRepository = SearchRepositoryImpl(database, time, testDispatchers)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun templateCrudPersistsAndSurfacesInUniversalSearch() = runTest {
        val created = automationRepository.saveTemplate(
            id = null,
            name = "Support Reply",
            content = "Hello {{name}}, regarding {{ticket_id}}.",
            category = "Email",
            pinned = true,
            favorite = false
        )

        val templates = automationRepository.observeTemplates().first()
        assertEquals(listOf(created.id), templates.map { it.id })
        assertEquals("Email", templates.first().category)

        val searchResults = searchRepository.searchOnce(SearchQueryRequest(query = "Support Reply"))
        assertEquals(listOf(created.id), searchResults.matchingTemplates.map { it.id })

        automationRepository.deleteTemplate(created.id)
        assertTrue(automationRepository.observeTemplates().first().isEmpty())
    }

    @Test
    fun workflowCrudValidatesPersistsAndExecutesDeterministically() = runTest {
        val workflow = automationRepository.saveWorkflow(
            id = null,
            name = "Clean & Upper",
            description = "Normalizes whitespace then uppercases",
            steps = listOf(
                WorkflowStep.TrimWhitespace(WhitespaceCleanMode.SINGLE_LINE),
                WorkflowStep.ChangeCase(TextCaseTarget.UPPER)
            ),
            pinned = false
        )

        val saved = automationRepository.observeWorkflows().first()
        assertEquals(1, saved.size)
        assertEquals(2, saved.first().steps.size)

        val execution = automationRepository.executeWorkflow("  hello   world \n ", workflow.steps)
        assertTrue(execution is WorkflowExecutionResult.Success)
        assertEquals("HELLO WORLD", (execution as WorkflowExecutionResult.Success).output)

        automationRepository.deleteWorkflow(workflow.id)
        assertTrue(automationRepository.observeWorkflows().first().isEmpty())
    }
}
