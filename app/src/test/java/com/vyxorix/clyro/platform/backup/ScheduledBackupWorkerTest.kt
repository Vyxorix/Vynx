package com.vyxorix.clyro.platform.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.vyxorix.clyro.AppContainer
import com.vyxorix.clyro.ClyroApplication
import com.vyxorix.clyro.core.common.DefaultDispatcherProvider
import com.vyxorix.clyro.core.common.TimeProvider
import com.vyxorix.clyro.core.database.ClyroDatabase
import com.vyxorix.clyro.core.security.BiometricKeyManager
import com.vyxorix.clyro.core.security.FileSecurityMetadataStore
import com.vyxorix.clyro.core.security.VaultSessionManager
import com.vyxorix.clyro.data.repository.AutomationRepositoryImpl
import com.vyxorix.clyro.data.repository.BackupRepositoryImpl
import com.vyxorix.clyro.data.repository.ClipboardRepositoryImpl
import com.vyxorix.clyro.data.repository.SearchRepositoryImpl
import com.vyxorix.clyro.data.repository.StorageManagementRepositoryImpl
import com.vyxorix.clyro.data.repository.VaultRepositoryImpl
import com.vyxorix.clyro.data.repository.WorkspaceAttachmentRepositoryImpl
import com.vyxorix.clyro.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.clyro.data.repository.WorkspaceRepositoryImpl
import com.vyxorix.clyro.feature.FakeUserPreferencesRepository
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
@Config(sdk = [35], application = ClyroApplication::class)
class ScheduledBackupWorkerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var appContext: Context
    private lateinit var database: ClyroDatabase
    private lateinit var prefsRepo: FakeUserPreferencesRepository

    @Before
    fun setUp() {
        appContext = ApplicationProvider.getApplicationContext()
        val app = appContext as ClyroApplication
        database = Room.inMemoryDatabaseBuilder(appContext, ClyroDatabase::class.java)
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
