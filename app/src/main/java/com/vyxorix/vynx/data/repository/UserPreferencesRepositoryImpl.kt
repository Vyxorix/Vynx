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

import com.vyxorix.vynx.core.datastore.UserPreferencesDataStore
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn

/**
 * DataStore-backed implementation of [UserPreferencesRepository] using a single shared stream
 * so all ViewModels share cached decoded preferences without redundant disk/protobuf work.
 */
class UserPreferencesRepositoryImpl(
    private val dataStore: UserPreferencesDataStore
) : UserPreferencesRepository {

    private val sharedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val userPreferences: Flow<UserPreferences> = dataStore.preferences
        .distinctUntilChanged()
        .shareIn(
            scope = sharedScope,
            started = SharingStarted.WhileSubscribed(5_000),
            replay = 1
        )

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.setThemeMode(themeMode)
    }

    override suspend fun setDefaultSortOrder(sortOrder: SortOrder) {
        dataStore.setDefaultSortOrder(sortOrder)
    }

    override suspend fun setClipboardRetentionDays(days: Int) {
        dataStore.setClipboardRetentionDays(days)
    }

    override suspend fun setCompactViewEnabled(enabled: Boolean) {
        dataStore.setCompactViewEnabled(enabled)
    }

    override suspend fun setShowPinnedSectionOnHome(show: Boolean) {
        dataStore.setShowPinnedSectionOnHome(show)
    }

    override suspend fun setShowRecentSectionOnHome(show: Boolean) {
        dataStore.setShowRecentSectionOnHome(show)
    }

    override suspend fun setSearchHistoryEnabled(enabled: Boolean) {
        dataStore.setSearchHistoryEnabled(enabled)
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.setAppLockEnabled(enabled)
    }

    override suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        dataStore.setBiometricUnlockEnabled(enabled)
    }

    override suspend fun setVaultEntryLocation(location: VaultEntryLocation) {
        dataStore.setVaultEntryLocation(location)
    }

    override suspend fun setVaultGestureShortcut(shortcut: VaultGestureShortcut) {
        dataStore.setVaultGestureShortcut(shortcut)
    }

    override suspend fun setAutoLockOnBackground(enabled: Boolean) {
        dataStore.setAutoLockOnBackground(enabled)
    }

    override suspend fun setInactivityLockTimeoutSeconds(seconds: Int) {
        dataStore.setInactivityLockTimeoutSeconds(seconds)
    }

    override suspend fun setSecureScreenInVault(enabled: Boolean) {
        dataStore.setSecureScreenInVault(enabled)
    }

    override suspend fun setScheduledBackupEnabled(enabled: Boolean) {
        dataStore.setScheduledBackupEnabled(enabled)
    }

    override suspend fun setScheduledBackupFrequencyHours(hours: Int) {
        dataStore.setScheduledBackupFrequencyHours(hours)
    }

    override suspend fun setScheduledBackupDestination(treeUri: String?, displayLabel: String?) {
        dataStore.setScheduledBackupDestination(treeUri, displayLabel)
    }

    override suspend fun setScheduledBackupRequireBatteryNotLow(required: Boolean) {
        dataStore.setScheduledBackupRequireBatteryNotLow(required)
    }

    override suspend fun recordLastBackupResult(
        timestampMillis: Long,
        status: String,
        succeeded: Boolean
    ) {
        dataStore.recordLastBackupResult(timestampMillis, status, succeeded)
    }
}
