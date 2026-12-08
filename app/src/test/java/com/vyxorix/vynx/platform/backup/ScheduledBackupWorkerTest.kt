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

package com.vyxorix.vynx.platform.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.vyxorix.vynx.AppContainer
import com.vyxorix.vynx.VynxApplication
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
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
import com.vyxorix.vynx.feature.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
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
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = VynxApplication::class)
class ScheduledBackupWorkerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var appContext: Context
    private lateinit var database: VynxDatabase
    private lateinit var prefsRepo: FakeUserPreferencesRepository

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        val app = appContext as VynxApplication
        database = Room.inMemoryDatabaseBuilder(appContext, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = FakeUserPreferencesRepository()
        val dispatchers = DefaultDispatcherProvider()
        val timeProvider = TimeProvider { 99_000L }
        val noOpBio = object : BiometricKeyManager {
            override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
            override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
            override fun deleteKey() = Unit
        }
        val sessionManager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("w_vault_meta.json").apply { delete() }),
            biometricKeyManager = noOpBio,
            timeProvider = timeProvider,
            pbkdf2Iterations = 10_000
        )
        val vaultRepo = VaultRepositoryImpl(
            database = database,
            sessionManager = sessionManager,
            vaultBlobsDir = tempFolder.newFolder("w_vault_blobs"),
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
        val attachmentsDir = tempFolder.newFolder("w_attachments")
        val backupRepo = BackupRepositoryImpl(
            database = database,
            attachmentsDir = attachmentsDir,
            preferencesRepository = prefsRepo,
            vaultSessionManager = sessionManager,
            vaultRepository = vaultRepo,
            timeProvider = timeProvider,
            dispatchers = dispatchers,
            pbkdf2Iterations = 10_000
        )

        val testContainer = object : AppContainer {
            override val dispatchers = dispatchers
            override val timeProvider = timeProvider
            override val database = this@ScheduledBackupWorkerTest.database
            override val userPreferencesRepository = prefsRepo
            override val workspaceRepository = WorkspaceRepositoryImpl(
                database.contentItemDao(), database.collectionDao(), database.tagDao(), dispatchers
            )
            override val clipboardRepository = ClipboardRepositoryImpl(database, timeProvider, dispatchers)
            override val organizationRepository = WorkspaceOrganizationRepositoryImpl(database, timeProvider, dispatchers)
            override val searchRepository = SearchRepositoryImpl(database, timeProvider, dispatchers)
            override val automationRepository = AutomationRepositoryImpl(database, timeProvider, dispatchers)
            override val vaultSessionManager = sessionManager
            override val vaultRepository = vaultRepo
            override val workspaceAttachmentRepository = WorkspaceAttachmentRepositoryImpl(
                database, attachmentsDir, timeProvider, dispatchers
            )
            override val backupRepository = backupRepo
            override val storageManagementRepository = StorageManagementRepositoryImpl(
                database, attachmentsDir, tempFolder.newFolder("w_vault_blobs_storage"), dispatchers
            )
        }
        app.setAppContainerForTest(testContainer)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun workerFailsAndRecordsErrorWhenFolderUriIsMissing() = runTest {
        prefsRepo.setScheduledBackupDestination(null, null)

        val worker = TestListenableWorkerBuilder<ScheduledBackupWorker>(appContext).build()
        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        val prefs = prefsRepo.userPreferences.first()
        assertFalse(prefs.lastBackupSucceeded)
        assertEquals("Failed: No backup folder configured.", prefs.lastBackupStatus)
    }

    @Test
    fun workerFailsAndRecordsErrorWhenSafPermissionRevoked() = runTest {
        prefsRepo.setScheduledBackupDestination(
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ABackups",
            displayLabel = "Backups"
        )

        val worker = TestListenableWorkerBuilder<ScheduledBackupWorker>(appContext).build()
        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        val prefs = prefsRepo.userPreferences.first()
        assertFalse(prefs.lastBackupSucceeded)
        assertTrue(prefs.lastBackupStatus.contains("permission missing or revoked"))
    }
}
