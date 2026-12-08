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
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.security.BiometricKeyManager
import com.vyxorix.vynx.core.security.FileSecurityMetadataStore
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupValidationException
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.feature.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackupRepositoryIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: VynxDatabase
    private lateinit var attachmentsDir: File
    private lateinit var vaultBlobsDir: File
    private lateinit var prefsRepo: FakeUserPreferencesRepository
    private lateinit var sessionManager: VaultSessionManager
    private lateinit var vaultRepo: VaultRepositoryImpl
    private lateinit var orgRepo: WorkspaceOrganizationRepositoryImpl
    private lateinit var attachmentRepo: WorkspaceAttachmentRepositoryImpl
    private lateinit var backupRepo: BackupRepositoryImpl

    private var clock = 50_000L
    private val timeProvider = TimeProvider { clock }
    private val dispatchers = DefaultDispatcherProvider()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        attachmentsDir = tempFolder.newFolder("workspace_attachments")
        vaultBlobsDir = tempFolder.newFolder("vault_blobs")
        prefsRepo = FakeUserPreferencesRepository()

        val noOpBiometrics = object : BiometricKeyManager {
            override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
            override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
            override fun deleteKey() = Unit
        }
        sessionManager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("vault_meta.json").apply { delete() }),
            biometricKeyManager = noOpBiometrics,
            timeProvider = timeProvider,
            pbkdf2Iterations = 10_000
        )
        vaultRepo = VaultRepositoryImpl(
            database = database,
            sessionManager = sessionManager,
            vaultBlobsDir = vaultBlobsDir,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
        orgRepo = WorkspaceOrganizationRepositoryImpl(database, timeProvider, dispatchers)
        attachmentRepo = WorkspaceAttachmentRepositoryImpl(database, attachmentsDir, timeProvider, dispatchers)
        backupRepo = BackupRepositoryImpl(
            database = database,
            attachmentsDir = attachmentsDir,
            preferencesRepository = prefsRepo,
            vaultSessionManager = sessionManager,
            vaultRepository = vaultRepo,
            timeProvider = timeProvider,
            dispatchers = dispatchers,
            pbkdf2Iterations = 10_000
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exportAndVerifyThenPreviewAndRestoreAcrossConflictStrategies() = runTest {
        sessionManager.setupCredential("123456".toCharArray())
        val col = orgRepo.saveCollection(null, "Projects", "Desc", null, null, null, pinned = true, favorite = false)
        val noteId = orgRepo.saveNoteOrSnippet(
            id = null,
            title = "Roadmap",
            content = "Ship phase 8 cleanly",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.MARKDOWN,
            languageLabel = null,
            collectionId = col.id,
            tagNames = listOf("release")
        )
        val attachmentPayload = "PDF-binary-bytes-123".toByteArray()
        attachmentRepo.attachBytesToItem(noteId, "roadmap.pdf", "application/pdf", attachmentPayload)
        vaultRepo.saveVaultItem(
            id = null,
            title = "API Key",
            textContent = "secret-token-xyz",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            pinned = false
        )

        val destFile = tempFolder.newFile("vynx-full.vynxbak")
        val exportResult = backupRepo.exportAndVerifyBackup(
            formatMode = BackupFormatMode.ENCRYPTED_FULL,
            appVersion = "0.1.0",
            includeVault = true,
            passphrase = "backup-secret".toCharArray(),
            openOutput = { destFile.outputStream() },
            openInputForVerification = { destFile.inputStream() }
        )

        assertTrue(exportResult.verified)
        assertEquals(1, exportResult.itemCount)
        assertEquals(1, exportResult.collectionCount)
        assertEquals(1, exportResult.attachmentCount)
        assertTrue(exportResult.vaultIncluded)
        assertEquals(1, exportResult.vaultItemCount)

        val backupBytes = destFile.readBytes()
        val preview = backupRepo.previewBackup(backupBytes, "backup-secret".toCharArray())
        assertTrue(preview.checksumVerified)
        assertEquals(1, preview.conflictingItems)

        // Wipe attachments on disk + wipe DB to verify true full restore
        attachmentsDir.listFiles()?.forEach { it.delete() }
        database.clearAllTables()
        assertEquals(0, database.contentItemDao().getAllStandardSnapshot().size)
        assertEquals(0, database.vaultDao().getAllEncryptedSnapshot().size)

        val restoreResult = backupRepo.restoreBackup(
            backupBytes = backupBytes,
            passphrase = "backup-secret".toCharArray(),
            conflictStrategy = RestoreConflictStrategy.SKIP_EXISTING,
            applyPreferences = false
        )
        assertEquals(1, restoreResult.restoredItems)
        assertEquals(1, restoreResult.restoredCollections)
        assertEquals(1, restoreResult.restoredAttachments)
        assertEquals(1, restoreResult.restoredVaultItems)

        val restoredAttachments = attachmentRepo.getAttachmentsForItem(noteId)
        assertEquals(1, restoredAttachments.size)
        val restoredFile = attachmentRepo.resolveAttachmentFile(restoredAttachments.single())
        assertArrayEquals(attachmentPayload, restoredFile.readBytes())

        // Keep Both should duplicate conflicting items & attachments safely
        val duplicateRestore = backupRepo.restoreBackup(
            backupBytes = backupBytes,
            passphrase = "backup-secret".toCharArray(),
            conflictStrategy = RestoreConflictStrategy.KEEP_BOTH,
            applyPreferences = false
        )
        assertEquals(1, duplicateRestore.restoredItems)
        assertEquals(2, database.contentItemDao().getAllStandardSnapshot().size)
        assertEquals(2, database.attachmentDao().getAllSnapshot().size)
        assertEquals(2, database.vaultDao().getAllEncryptedSnapshot().size)
    }

    @Test
    fun failedWriteVerificationIsRejected() = runTest {
        orgRepo.saveNoteOrSnippet(null, "N", "B", ContentType.NOTE, NoteFormat.PLAIN, null, null, emptyList())
        val buffer = ByteArrayOutputStream()
        var threw = false
        try {
            backupRepo.exportAndVerifyBackup(
                formatMode = BackupFormatMode.WORKSPACE_ZIP,
                appVersion = "0.1.0",
                includeVault = false,
                passphrase = null,
                openOutput = { buffer },
                openInputForVerification = { ByteArrayInputStream("truncated".toByteArray()) }
            )
        } catch (_: BackupValidationException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun failedRestoreDoesNotDestroyExistingData() = runTest {
        val noteId = orgRepo.saveNoteOrSnippet(
            id = null,
            title = "Important Existing Note",
            content = "Must survive bad restore",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = null,
            tagNames = emptyList()
        )
        prefsRepo.setThemeMode(ThemeMode.DARK)

        val corrupted = "corrupted-bytes".toByteArray()
        var failed = false
        try {
            backupRepo.restoreBackup(corrupted, null, RestoreConflictStrategy.OVERWRITE_EXISTING, true)
        } catch (_: BackupValidationException) {
            failed = true
        }

        assertTrue(failed)
        val preserved = database.contentItemDao().getById(noteId)
        assertEquals("Important Existing Note", preserved?.title)
        assertEquals(ThemeMode.DARK, prefsRepo.userPreferences.first().themeMode)
    }

    @Test
    fun workspaceZipExcludesVaultData() = runTest {
        sessionManager.setupCredential("123456".toCharArray())
        vaultRepo.saveVaultItem(null, "Private Secret", "Top secret", ContentType.NOTE, NoteFormat.PLAIN, null, false)
        orgRepo.saveNoteOrSnippet(null, "Public Note", "Public", ContentType.NOTE, NoteFormat.PLAIN, null, null, emptyList())

        val (zipBytes, result) = backupRepo.buildBackupBytes(
            formatMode = BackupFormatMode.WORKSPACE_ZIP,
            appVersion = "0.1.0",
            includeVault = true,
            passphrase = null
        )
        assertFalse(result.vaultIncluded)
        assertEquals(0, result.vaultItemCount)
        assertFalse(zipBytes.decodeToString().contains("Top secret"))
        assertFalse(zipBytes.decodeToString().contains("Private Secret"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun workspaceAttachmentsRejectVideoMimeType() = runTest {
        val noteId = orgRepo.saveNoteOrSnippet(null, "N", "B", ContentType.NOTE, NoteFormat.PLAIN, null, null, emptyList())
        attachmentRepo.attachBytesToItem(noteId, "clip.mp4", "video/mp4", byteArrayOf(1, 2, 3))
    }
}
