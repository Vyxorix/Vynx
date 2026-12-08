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

package com.vyxorix.vynx.domain.model

/**
 * Persisted non-secret application preferences managed through DataStore.
 */
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultSortOrder: SortOrder = SortOrder.UPDATED_DESC,
    val clipboardRetentionDays: Int = DEFAULT_CLIPBOARD_RETENTION_DAYS,
    val compactViewEnabled: Boolean = false,
    val showPinnedSectionOnHome: Boolean = true,
    val showRecentSectionOnHome: Boolean = true,
    val searchHistoryEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val biometricUnlockEnabled: Boolean = false,
    val vaultEntryLocation: VaultEntryLocation = VaultEntryLocation.TOP_BAR_DISCREET,
    val vaultGestureShortcut: VaultGestureShortcut = VaultGestureShortcut.DOUBLE_TAP_TITLE,
    val autoLockOnBackground: Boolean = true,
    val inactivityLockTimeoutSeconds: Int = DEFAULT_INACTIVITY_LOCK_SECONDS,
    val secureScreenInVault: Boolean = true,
    val scheduledBackupEnabled: Boolean = false,
    val scheduledBackupFrequencyHours: Int = DEFAULT_SCHEDULED_BACKUP_HOURS,
    val scheduledBackupTreeUri: String? = null,
    val scheduledBackupTreeLabel: String? = null,
    val scheduledBackupRequireBatteryNotLow: Boolean = true,
    val lastBackupTimestampMillis: Long = 0L,
    val lastBackupStatus: String = "",
    val lastBackupSucceeded: Boolean = true
) {
    companion object {
        const val DEFAULT_CLIPBOARD_RETENTION_DAYS: Int = 30
        const val RETENTION_FOREVER_DAYS: Int = 0
        const val DEFAULT_INACTIVITY_LOCK_SECONDS: Int = 60
        const val DEFAULT_SCHEDULED_BACKUP_HOURS: Int = 24
    }
}
