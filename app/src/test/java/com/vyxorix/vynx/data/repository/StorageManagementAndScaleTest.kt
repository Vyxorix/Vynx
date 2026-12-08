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
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.security.BiometricKeyManager
import com.vyxorix.vynx.core.security.FileSecurityMetadataStore
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.ProtectionScope
import com.vyxorix.vynx.domain.model.SearchQueryRequest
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
import java.io.File
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StorageManagementAndScaleTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: VynxDatabase
    private lateinit var workspaceAttachmentsDir: File
    private lateinit var vaultBlobsDir: File
    private lateinit var storageRepo: StorageManagementRepositoryImpl
    private lateinit var searchRepo: SearchRepositoryImpl
    private lateinit var sessionManager: VaultSessionManager
    private lateinit var vaultRepo: VaultRepositoryImpl

    private val dispatchers = DefaultDispatcherProvider()
    private val timeProvider = TimeProvider { 123_456L }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        workspaceAttachmentsDir = tempFolder.newFolder("scale_attachments")
        vaultBlobsDir = tempFolder.newFolder("scale_vault_blobs")
        val noOpBiometrics = object : BiometricKeyManager {
            override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
            override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
            override fun deleteKey() = Unit
        }
        sessionManager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("scale_vault.json").apply { delete() }),
            biometricKeyManager = noOpBiometrics,
            timeProvider = timeProvider,
            pbkdf2Iterations = 10_000
        )
        vaultRepo = VaultRepositoryImpl(database, sessionManager, vaultBlobsDir, timeProvider, dispatchers)
        searchRepo = SearchRepositoryImpl(database, timeProvider, dispatchers)
        storageRepo = StorageManagementRepositoryImpl(
            database = database,
            workspaceAttachmentsDir = workspaceAttachmentsDir,
            vaultBlobsDir = vaultBlobsDir,
            dispatchers = dispatchers
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun largeDatasetSearchBoundsResultsAndIsolatesVault() = runTest {
        sessionManager.setupCredential("123456".toCharArray())
        val itemDao = database.contentItemDao()
        for (i in 1..1200) {
            itemDao.upsert(
                ContentItemEntity(
                    id = "item-$i",
                    title = "Scale Benchmark Note $i",
                    contentType = ContentType.NOTE,
                    textContent = "Offline searchable payload token_alpha item $i",
                    source = "test",
                    collectionId = null,
                    createdAt = i.toLong(),
                    updatedAt = i.toLong(),
                    lastAccessedAt = i.toLong(),
                    pinned = false,
                    favorite = false,
                    archived = false,
                    expiresAt = null,
                    deletedAt = null,
                    protectionScope = ProtectionScope.STANDARD,
                    contentFormat = NoteFormat.PLAIN
                )
            )
        }
        vaultRepo.saveVaultItem(
            id = null,
            title = "Vault token_alpha Secret",
            textContent = "Never surface in ordinary search",
            contentType = ContentType.NOTE
        )

        val results = searchRepo.observeSearchResults(SearchQueryRequest(query = "token_alpha")).first()
        assertTrue(results.items.isNotEmpty())
        assertTrue(results.items.size <= 500)
        assertFalse(results.items.any { it.entry.item.title.contains("Vault token_alpha") })
    }

    @Test
    fun storageCleanupEmptiesTrashAndClearsWorkspaceWhilePreservingVault() = runTest {
        sessionManager.setupCredential("123456".toCharArray())
        vaultRepo.saveVaultItem(
            id = null,
            title = "Preserved Vault Note",
            textContent = "Sensitive encrypted data",
            contentType = ContentType.NOTE
        )
        val attachmentRepo = WorkspaceAttachmentRepositoryImpl(
            database, workspaceAttachmentsDir, timeProvider, dispatchers
        )
        val itemDao = database.contentItemDao()
        itemDao.upsert(
            ContentItemEntity(
                id = "active-1",
                title = "Active Item",
                contentType = ContentType.NOTE,
                textContent = "Keep until workspace delete",
                source = "user",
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
        itemDao.upsert(
            ContentItemEntity(
                id = "trashed-1",
                title = "Trashed Item",
                contentType = ContentType.NOTE,
                textContent = "To purge",
                source = "user",
                collectionId = null,
                createdAt = 1L,
                updatedAt = 1L,
                lastAccessedAt = 1L,
                pinned = false,
                favorite = false,
                archived = false,
                expiresAt = null,
                deletedAt = 100L,
                protectionScope = ProtectionScope.STANDARD
            )
        )
        attachmentRepo.attachBytesToItem("trashed-1", "trash.txt", "text/plain", "trash".toByteArray())

        val before = storageRepo.getStorageSummary()
        assertEquals(1, before.activeItemsCount)
        assertEquals(1, before.trashedItemsCount)
        assertEquals(1, before.attachmentCount)
        assertEquals(1, before.vaultItemCount)

        val emptied = storageRepo.emptyWorkspaceTrash()
        assertEquals(1, emptied)
        val afterEmptyTrash = storageRepo.getStorageSummary()
        assertEquals(0, afterEmptyTrash.trashedItemsCount)
        assertEquals(0, afterEmptyTrash.attachmentCount)
        assertEquals(1, afterEmptyTrash.activeItemsCount)
        assertEquals(1, afterEmptyTrash.vaultItemCount)

        storageRepo.deleteAllOrdinaryWorkspaceData()
        val afterClearWorkspace = storageRepo.getStorageSummary()
        assertEquals(0, afterClearWorkspace.activeItemsCount)
        assertEquals(1, afterClearWorkspace.vaultItemCount)
    }
}
