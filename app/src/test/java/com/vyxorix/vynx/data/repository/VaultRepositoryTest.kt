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
import com.vyxorix.vynx.core.security.BiometricKeyManager
import com.vyxorix.vynx.core.security.FileSecurityMetadataStore
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.SearchQueryRequest
import com.vyxorix.vynx.domain.model.VaultLockedException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.Cipher

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VaultRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: VynxDatabase
    private lateinit var sessionManager: VaultSessionManager
    private lateinit var vaultRepository: VaultRepositoryImpl
    private lateinit var orgRepository: WorkspaceOrganizationRepositoryImpl
    private lateinit var searchRepository: SearchRepositoryImpl
    private lateinit var blobsDir: File
    private var nowMillis: Long = 50_000L

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private val noOpBiometrics = object : BiometricKeyManager {
        override fun createEncryptCipher(): Cipher = throw UnsupportedOperationException()
        override fun createDecryptCipher(iv: ByteArray): Cipher = throw UnsupportedOperationException()
        override fun deleteKey() = Unit
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VynxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val time = TimeProvider { nowMillis }
        blobsDir = tempFolder.newFolder("vault_blobs")
        sessionManager = VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(tempFolder.newFile("vault_meta.json").apply { delete() }),
            biometricKeyManager = noOpBiometrics,
            timeProvider = time,
            pbkdf2Iterations = 10_000
        )
        vaultRepository = VaultRepositoryImpl(database, sessionManager, blobsDir, time, testDispatchers)
        orgRepository = WorkspaceOrganizationRepositoryImpl(database, time, testDispatchers)
        searchRepository = SearchRepositoryImpl(database, time, testDispatchers)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun unauthenticatedRepositoryPathsRejectAccessAndNeverLeakPlaintext() = runTest {
        sessionManager.setupCredential("pass1234".toCharArray())
        val saved = vaultRepository.saveVaultItem(
            id = null,
            title = "TopSecretVaultTitle",
            textContent = "UltraConfidentialSeedPhrase99",
            contentType = ContentType.NOTE
        )

        // Raw encrypted row in SQLite must NOT expose plaintext strings
        val rawEntity = database.vaultDao().getEncryptedById(saved.id)!!
        val rawBlobAscii = rawEntity.encryptedPayload.toString(Charsets.UTF_8)
        assertFalse(rawBlobAscii.contains("TopSecretVaultTitle"))
        assertFalse(rawBlobAscii.contains("UltraConfidentialSeedPhrase99"))

        // Ordinary search MUST never see Vault data
        val searchHits = searchRepository.searchOnce(SearchQueryRequest(query = "UltraConfidentialSeedPhrase99"))
        assertTrue(searchHits.items.isEmpty())

        // Lock Vault -> observe emits empty and all authenticated paths throw VaultLockedException
        sessionManager.lock()
        assertTrue(vaultRepository.observeVaultItems().first().isEmpty())
        assertTrue(runCatching { vaultRepository.getVaultItemById(saved.id) }.exceptionOrNull() is VaultLockedException)
        assertTrue(
            runCatching {
                vaultRepository.saveVaultItem(null, "X", "Y", ContentType.NOTE)
            }.exceptionOrNull() is VaultLockedException
        )
        assertTrue(
            runCatching {
                vaultRepository.exportEncryptedBackup("backup123".toCharArray(), "0.1.0")
            }.exceptionOrNull() is VaultLockedException
        )
    }

    @Test
    fun attachmentEncryptionRejectsVideoAndWorkspaceMovesWorkSafely() = runTest {
        sessionManager.setupCredential("pass1234".toCharArray())

        // Video import rejected explicitly
        val videoRejected = runCatching {
            vaultRepository.importVaultAttachment("clip.mp4", "video/mp4", byteArrayOf(1, 2, 3))
        }.exceptionOrNull()
        assertTrue(videoRejected is IllegalArgumentException)

        // Image attachment encrypted on disk and verified on decrypt
        val imageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 10, 20, 30)
        val attached = vaultRepository.importVaultAttachment("id-card.png", "image/png", imageBytes)
        val blobFile = File(blobsDir, "${attached.attachment!!.blobId}.enc")
        assertTrue(blobFile.exists())
        assertFalse(blobFile.readBytes().contentEquals(imageBytes))
        assertArrayEquals(imageBytes, vaultRepository.decryptAttachmentBytes(attached))

        // Move ordinary item into Vault deletes plaintext from content_items & search
        val ordinaryId = orgRepository.saveNoteOrSnippet(
            id = null,
            title = "Moveable Secret",
            content = "Sensitive migration content",
            contentType = ContentType.NOTE,
            contentFormat = NoteFormat.PLAIN,
            languageLabel = null,
            collectionId = null,
            tagNames = emptyList()
        )
        val movedToVault = vaultRepository.moveOrdinaryItemToVault(ordinaryId)
        assertNull(database.contentItemDao().getById(ordinaryId))
        assertTrue(searchRepository.searchOnce(SearchQueryRequest(query = "Sensitive migration content")).items.isEmpty())
        assertEquals("Moveable Secret", vaultRepository.getVaultItemById(movedToVault.id)?.title)

        // Move back out to ordinary workspace wipes encrypted copy
        val restoredOrdinaryId = vaultRepository.moveVaultItemToOrdinaryWorkspace(movedToVault.id)
        assertNotNull(database.contentItemDao().getById(restoredOrdinaryId))
        assertNull(database.vaultDao().getEncryptedById(movedToVault.id))
    }

    @Test
    fun encryptedBackupExportPreviewAndImportAreAtomicAndSafe() = runTest {
        sessionManager.setupCredential("pass1234".toCharArray())
        val note = vaultRepository.saveVaultItem(
            id = null,
            title = "Recovery Codes",
            textContent = "CODE-1111-2222",
            contentType = ContentType.NOTE
        )
        val docBytes = "private document text".toByteArray(Charsets.UTF_8)
        vaultRepository.importVaultAttachment("doc.txt", "text/plain", docBytes)

        val backupEnvelope = vaultRepository.exportEncryptedBackup("export-secret".toCharArray(), "0.1.0")

        // Wrong passphrase must fail safely
        val wrongPreview = runCatching {
            vaultRepository.previewEncryptedBackup("wrong-secret".toCharArray(), backupEnvelope)
        }.exceptionOrNull()
        assertTrue(wrongPassErrorOrSecurity(wrongPreview))

        val preview = vaultRepository.previewEncryptedBackup("export-secret".toCharArray(), backupEnvelope)
        assertEquals(2, preview.itemCount)
        assertEquals(1, preview.attachmentCount)

        // Delete one item locally, then restore backup -> imports missing item & skips existing duplicate
        vaultRepository.deleteVaultItem(note.id)
        assertEquals(1, vaultRepository.observeVaultItems().first().size)

        val importResult = vaultRepository.importEncryptedBackup("export-secret".toCharArray(), backupEnvelope)
        assertEquals(1, importResult.importedItems)
        assertEquals(1, importResult.skippedDuplicates)
        val afterImport = vaultRepository.observeVaultItems().first()
        assertEquals(2, afterImport.size)
        assertEquals("CODE-1111-2222", vaultRepository.getVaultItemById(note.id)?.textContent)
    }

    private fun wrongPassErrorOrSecurity(error: Throwable?): Boolean =
        error is GeneralSecurityException || error is IllegalArgumentException
}
