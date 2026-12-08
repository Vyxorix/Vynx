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

package com.vyxorix.vynx.domain.repository

import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import kotlinx.coroutines.flow.Flow

/**
 * Contract for reading and persisting non-secret user preferences.
 */
interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>

    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setDefaultSortOrder(sortOrder: SortOrder)
    suspend fun setClipboardRetentionDays(days: Int)
    suspend fun setCompactViewEnabled(enabled: Boolean)
    suspend fun setShowPinnedSectionOnHome(show: Boolean)
    suspend fun setShowRecentSectionOnHome(show: Boolean)
    suspend fun setSearchHistoryEnabled(enabled: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setBiometricUnlockEnabled(enabled: Boolean)
    suspend fun setVaultEntryLocation(location: VaultEntryLocation)
    suspend fun setVaultGestureShortcut(shortcut: VaultGestureShortcut)
    suspend fun setAutoLockOnBackground(enabled: Boolean)
    suspend fun setInactivityLockTimeoutSeconds(seconds: Int)
    suspend fun setSecureScreenInVault(enabled: Boolean)
    suspend fun setScheduledBackupEnabled(enabled: Boolean)
    suspend fun setScheduledBackupFrequencyHours(hours: Int)
    suspend fun setScheduledBackupDestination(treeUri: String?, displayLabel: String?)
    suspend fun setScheduledBackupRequireBatteryNotLow(required: Boolean)
    suspend fun recordLastBackupResult(timestampMillis: Long, status: String, succeeded: Boolean)
}
