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

import android.content.Context
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.SystemTimeProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.database.VynxDatabase
import com.vyxorix.vynx.core.datastore.UserPreferencesDataStore
import com.vyxorix.vynx.core.datastore.vynxPreferencesDataStore
import com.vyxorix.vynx.core.security.AndroidKeystoreBiometricKeyManager
import com.vyxorix.vynx.core.security.FileSecurityMetadataStore
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.data.repository.AutomationRepositoryImpl
import com.vyxorix.vynx.data.repository.BackupRepositoryImpl
import com.vyxorix.vynx.data.repository.ClipboardRepositoryImpl
import com.vyxorix.vynx.data.repository.SearchRepositoryImpl
import com.vyxorix.vynx.data.repository.StorageManagementRepositoryImpl
import com.vyxorix.vynx.data.repository.UserPreferencesRepositoryImpl
import com.vyxorix.vynx.data.repository.VaultRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceAttachmentRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceOrganizationRepositoryImpl
import com.vyxorix.vynx.data.repository.WorkspaceRepositoryImpl
import com.vyxorix.vynx.domain.repository.AutomationRepository
import com.vyxorix.vynx.domain.repository.BackupRepository
import com.vyxorix.vynx.domain.repository.ClipboardRepository
import com.vyxorix.vynx.domain.repository.SearchRepository
import com.vyxorix.vynx.domain.repository.StorageManagementRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.VaultRepository
import com.vyxorix.vynx.domain.repository.WorkspaceAttachmentRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import com.vyxorix.vynx.domain.repository.WorkspaceRepository
import com.vyxorix.vynx.platform.widget.VynxWidgetUpdater
import java.io.File

/**
 * Manual dependency container for VYNX.
 */
interface AppContainer {
    val dispatchers: DispatcherProvider
    val timeProvider: TimeProvider
    val database: VynxDatabase
    val userPreferencesRepository: UserPreferencesRepository
    val workspaceRepository: WorkspaceRepository
    val clipboardRepository: ClipboardRepository
    val organizationRepository: WorkspaceOrganizationRepository
    val searchRepository: SearchRepository
    val automationRepository: AutomationRepository
    val vaultSessionManager: VaultSessionManager
    val vaultRepository: VaultRepository
    val workspaceAttachmentRepository: WorkspaceAttachmentRepository
    val backupRepository: BackupRepository
    val storageManagementRepository: StorageManagementRepository
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext = context.applicationContext

    override val dispatchers: DispatcherProvider by lazy {
        DefaultDispatcherProvider()
    }

    override val timeProvider: TimeProvider by lazy {
        SystemTimeProvider()
    }

    override val database: VynxDatabase by lazy {
        VynxDatabase.create(appContext)
    }

    private val preferencesDataStore: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext.vynxPreferencesDataStore)
    }

    override val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepositoryImpl(preferencesDataStore)
    }

    override val workspaceRepository: WorkspaceRepository by lazy {
        WorkspaceRepositoryImpl(
            contentItemDao = database.contentItemDao(),
            collectionDao = database.collectionDao(),
            tagDao = database.tagDao(),
            dispatchers = dispatchers
        )
    }

    override val clipboardRepository: ClipboardRepository by lazy {
        ClipboardRepositoryImpl(
            database = database,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val organizationRepository: WorkspaceOrganizationRepository by lazy {
        WorkspaceOrganizationRepositoryImpl(
            database = database,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val searchRepository: SearchRepository by lazy {
        SearchRepositoryImpl(
            database = database,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val automationRepository: AutomationRepository by lazy {
        AutomationRepositoryImpl(
            database = database,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val vaultSessionManager: VaultSessionManager by lazy {
        VaultSessionManager(
            metadataStore = FileSecurityMetadataStore(
                File(appContext.filesDir, "vynx_security/vault_metadata.json")
            ),
            biometricKeyManager = AndroidKeystoreBiometricKeyManager(),
            timeProvider = timeProvider
        )
    }

    override val vaultRepository: VaultRepository by lazy {
        VaultRepositoryImpl(
            database = database,
            sessionManager = vaultSessionManager,
            vaultBlobsDir = File(appContext.filesDir, "vault_blobs"),
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val workspaceAttachmentRepository: WorkspaceAttachmentRepository by lazy {
        WorkspaceAttachmentRepositoryImpl(
            database = database,
            attachmentsDir = File(appContext.filesDir, "workspace_attachments"),
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )
    }

    override val backupRepository: BackupRepository by lazy {
        BackupRepositoryImpl(
            database = database,
            attachmentsDir = File(appContext.filesDir, "workspace_attachments"),
            preferencesRepository = userPreferencesRepository,
            vaultSessionManager = vaultSessionManager,
            vaultRepository = vaultRepository,
            timeProvider = timeProvider,
            dispatchers = dispatchers,
            onWorkspaceMutated = { VynxWidgetUpdater.refresh(appContext) }
        )
    }

    override val storageManagementRepository: StorageManagementRepository by lazy {
        StorageManagementRepositoryImpl(
            database = database,
            workspaceAttachmentsDir = File(appContext.filesDir, "workspace_attachments"),
            vaultBlobsDir = File(appContext.filesDir, "vault_blobs"),
            dispatchers = dispatchers,
            onWorkspaceMutated = { VynxWidgetUpdater.refresh(appContext) }
        )
    }
}
