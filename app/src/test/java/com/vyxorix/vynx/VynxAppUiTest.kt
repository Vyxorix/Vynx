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

package com.vyxorix.vynx

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.designsystem.VynxTheme
import com.vyxorix.vynx.core.security.BiometricKeyManager
import com.vyxorix.vynx.core.security.FileSecurityMetadataStore
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.data.repository.AutomationRepositoryImpl
import com.vyxorix.vynx.data.repository.BackupRepositoryImpl
import com.vyxorix.vynx.data.repository.ClipboardRepositoryImpl
import com.vyxorix.vynx.data.repository.SearchRepositoryImpl
import com.vyxorix.vynx.data.repository.StorageManagementRepositoryImpl
import com.vyxorix.vynx.data.repository.VaultRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceAttachmentRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceRepositoryImpl
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.feature.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VynxAppUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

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
    fun navigationManualClipboardCaptureCollectionsAndSettingsThemeWork() {
        val prefsRepo = FakeUserPreferencesRepository()
        val workspaceRepo = WorkspaceRepositoryImpl(
            contentItemDao = database.contentItemDao(),
            collectionDao = database.collectionDao(),
            tagDao = database.tagDao()
        )
        val time = TimeProvider { 10_000L }
        val dispatchers = DefaultDispatcherProvider()
        val clipboardRepo = ClipboardRepositoryImpl(database = database, timeProvider = time)
        val orgRepo = WorkspaceOrganizationRepositoryImpl(database = database, timeProvider = time)
        val searchRepo = SearchRepositoryImpl(
            database = database,
            timeProvider = time,
            dispatchers = dispatchers
        )
        val automationRepo = AutomationRepositoryImpl(
            database = database,
            timeProvider = time,
            dispatchers = dispatchers
        )
        val noOpBiometrics = object : BiometricKeyManager {
            override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
            override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
            override fun deleteKey() = Unit
        }
        val vaultSessionManager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("ui_vault_meta.json").apply { delete() }),
            biometricKeyManager = noOpBiometrics,
            timeProvider = time,
            pbkdf2Iterations = 10_000
        )
        val vaultRepo = VaultRepositoryImpl(
            database = database,
            sessionManager = vaultSessionManager,
            vaultBlobsDir = tempFolder.newFolder("ui_vault_blobs"),
            timeProvider = time,
            dispatchers = dispatchers
        )
        val uiAttachmentsDir = tempFolder.newFolder("ui_workspace_attachments")
        val attachmentRepo = WorkspaceAttachmentRepositoryImpl(
            database = database,
            attachmentsDir = uiAttachmentsDir,
            timeProvider = time,
            dispatchers = dispatchers
        )
        val backupRepo = BackupRepositoryImpl(
            database = database,
            attachmentsDir = uiAttachmentsDir,
            preferencesRepository = prefsRepo,
            vaultSessionManager = vaultSessionManager,
            vaultRepository = vaultRepo,
            timeProvider = time,
            dispatchers = dispatchers,
            pbkdf2Iterations = 10_000
        )
        val storageRepo = StorageManagementRepositoryImpl(
            database = database,
            workspaceAttachmentsDir = uiAttachmentsDir,
            vaultBlobsDir = tempFolder.newFolder("ui_vault_blobs_storage"),
            dispatchers = dispatchers
        )

        composeRule.setContent {
            val prefs by prefsRepo.userPreferences
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            VynxTheme(themeMode = prefs.themeMode) {
                VynxApp(
                    workspaceRepository = workspaceRepo,
                    clipboardRepository = clipboardRepo,
                    organizationRepository = orgRepo,
                    searchRepository = searchRepo,
                    automationRepository = automationRepo,
                    vaultSessionManager = vaultSessionManager,
                    vaultRepository = vaultRepo,
                    preferencesRepository = prefsRepo,
                    workspaceAttachmentRepository = attachmentRepo,
                    backupRepository = backupRepo,
                    storageManagementRepository = storageRepo,
                    timeProvider = time,
                    dispatchers = dispatchers
                )
            }
        }

        // Home is displayed initially
        waitForText("Workspace Overview")
        composeRule.onNodeWithText("Workspace Overview").assertIsDisplayed()

        // Navigate to Clipboard via bottom navigation and capture a manual entry
        composeRule.onNodeWithContentDescription("Clipboard workspace").performClick()
        waitForText("Manual entry")
        composeRule.onNodeWithText("Manual entry").performClick()

        waitForText("Clipboard text")
        composeRule.onNodeWithText("Title (optional)").performTextInput("My Test Clip")
        composeRule.onNodeWithText("Clipboard text").performTextInput("Hello VYNX clipboard")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Clipboard text").fetchSemanticsNodes().isEmpty()
        }
        waitForText("My Test Clip")
        composeRule.onNodeWithText("My Test Clip").assertIsDisplayed()
        composeRule.onNodeWithText("Hello VYNX clipboard").assertIsDisplayed()

        // Navigate to Collections & Notes workspace
        composeRule.onNodeWithContentDescription("Collections and folders").performClick()
        waitForText("New Note")
        waitForText("My Test Clip")
        composeRule.onNodeWithText("My Test Clip").assertIsDisplayed()

        // Navigate to Tools tab and exercise Case Converter preserving input
        composeRule.onNodeWithContentDescription("Text toolkit").performClick()
        waitForText("Offline Text Toolkit")
        composeRule.onNodeWithText("Offline Text Toolkit").assertIsDisplayed()

        composeRule.onNodeWithTag("tools_hub_list").performScrollToNode(hasText("Case Converter"))
        composeRule.onNodeWithText("Case Converter").performClick()
        waitForText("UPPERCASE")
        composeRule.onNodeWithText("Enter text to convert case…").performTextInput("hello vynx")
        composeRule.onNodeWithText("UPPERCASE").performScrollTo().performClick()
        composeRule.onNodeWithTag("tools_detail_list").performScrollToNode(hasText("HELLO VYNX"))
        waitForText("HELLO VYNX")
        composeRule.onNodeWithText("HELLO VYNX").assertIsDisplayed()
        composeRule.onNodeWithTag("tools_detail_list").performScrollToNode(hasText("hello vynx"))
        composeRule.onNodeWithText("hello vynx").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back to all tools").performClick()
        waitForText("Offline Text Toolkit")

        // Verify Templates and Workflows tabs inside Tools
        composeRule.onNodeWithText("Templates").performClick()
        waitForText("Reusable Templates")
        composeRule.onNodeWithText("Workflows").performClick()
        waitForText("Text Workflows")

        composeRule.onNodeWithContentDescription("Universal search").performClick()
        waitForText("Universal search")
        composeRule.onNodeWithText("Universal search").assertIsDisplayed()

        // Perform a real search query inside the Search tab and verify captured entry appears
        composeRule.onNodeWithText("Search clipboard, notes, code, tags…").performTextInput("Hello VYNX")
        waitForText("My Test Clip")
        composeRule.onNodeWithText("My Test Clip").assertIsDisplayed()

        // Clear search query back to discovery view
        composeRule.onNodeWithContentDescription("Clear search query").performClick()
        waitForText("Universal search")

        // Open Settings and change theme
        composeRule.onNodeWithContentDescription("Open settings").performClick()
        waitForText("Appearance")
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Dark").performClick()

        val savedTheme = runBlocking { prefsRepo.userPreferences.first().themeMode }
        assertEquals(ThemeMode.DARK, savedTheme)

        // Verify Backup & Restore and Storage & Open-source licenses appear in Settings
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText("Backup & Restore"))
        waitForText("Export Encrypted Backup (.vynxbak)")
        composeRule.onNodeWithText("Export Encrypted Backup (.vynxbak)").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText("Open-source licenses"))
        waitForText("Open-source licenses")
        composeRule.onNodeWithText("Open-source licenses").assertIsDisplayed()

        // Navigate back
        composeRule.onNodeWithContentDescription("Navigate back").performClick()
        waitForText("Universal search")
        composeRule.onNodeWithText("Universal search").assertIsDisplayed()

        // Discreet Vault icon opens the Private Vault setup/authentication gate
        composeRule.onNodeWithContentDescription("Open Private Vault").performClick()
        waitForText("Private Vault")
        composeRule.onNodeWithText("Set Vault & App Lock Password / PIN").assertIsDisplayed()
    }

    private fun waitForText(text: String) {
        try {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (t: Throwable) {
            val tree = runCatching { composeRule.onRoot(useUnmergedTree = true).printToString() }
                .getOrDefault("<unavailable>")
            throw AssertionError("Timed out waiting for text '$text'. Semantics tree:\n$tree", t)
        }
    }
}
