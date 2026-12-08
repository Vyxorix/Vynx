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

package com.vyxorix.vynx.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.vynxPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vynx_preferences"
)

/**
 * Local DataStore wrapper persisting non-secret user preferences across restarts.
 */
class UserPreferencesDataStore(
    private val dataStore: DataStore<Preferences>
) {

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                defaultSortOrder = prefs[Keys.DEFAULT_SORT_ORDER]
                    ?.let { raw -> runCatching { SortOrder.valueOf(raw) }.getOrNull() }
                    ?: SortOrder.UPDATED_DESC,
                clipboardRetentionDays = prefs[Keys.CLIPBOARD_RETENTION_DAYS]
                    ?: UserPreferences.DEFAULT_CLIPBOARD_RETENTION_DAYS,
                compactViewEnabled = prefs[Keys.COMPACT_VIEW_ENABLED] ?: false,
                showPinnedSectionOnHome = prefs[Keys.SHOW_PINNED_SECTION_ON_HOME] ?: true,
                showRecentSectionOnHome = prefs[Keys.SHOW_RECENT_SECTION_ON_HOME] ?: true,
                searchHistoryEnabled = prefs[Keys.SEARCH_HISTORY_ENABLED] ?: true,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                biometricUnlockEnabled = prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] ?: false,
                vaultEntryLocation = prefs[Keys.VAULT_ENTRY_LOCATION]
                    ?.let { raw -> runCatching { VaultEntryLocation.valueOf(raw) }.getOrNull() }
                    ?: VaultEntryLocation.TOP_BAR_DISCREET,
                vaultGestureShortcut = prefs[Keys.VAULT_GESTURE_SHORTCUT]
                    ?.let { raw -> runCatching { VaultGestureShortcut.valueOf(raw) }.getOrNull() }
                    ?: VaultGestureShortcut.DOUBLE_TAP_TITLE,
                autoLockOnBackground = prefs[Keys.AUTO_LOCK_ON_BACKGROUND] ?: true,
                inactivityLockTimeoutSeconds = prefs[Keys.INACTIVITY_LOCK_TIMEOUT_SECONDS]
                    ?: UserPreferences.DEFAULT_INACTIVITY_LOCK_SECONDS,
                secureScreenInVault = prefs[Keys.SECURE_SCREEN_IN_VAULT] ?: true,
                scheduledBackupEnabled = prefs[Keys.SCHEDULED_BACKUP_ENABLED] ?: false,
                scheduledBackupFrequencyHours = prefs[Keys.SCHEDULED_BACKUP_FREQUENCY_HOURS]
                    ?: UserPreferences.DEFAULT_SCHEDULED_BACKUP_HOURS,
                scheduledBackupTreeUri = prefs[Keys.SCHEDULED_BACKUP_TREE_URI],
                scheduledBackupTreeLabel = prefs[Keys.SCHEDULED_BACKUP_TREE_LABEL],
                scheduledBackupRequireBatteryNotLow = prefs[Keys.SCHEDULED_BACKUP_REQUIRE_BATTERY_NOT_LOW] ?: true,
                lastBackupTimestampMillis = prefs[Keys.LAST_BACKUP_TIMESTAMP_MILLIS] ?: 0L,
                lastBackupStatus = prefs[Keys.LAST_BACKUP_STATUS] ?: "",
                lastBackupSucceeded = prefs[Keys.LAST_BACKUP_SUCCEEDED] ?: true
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setDefaultSortOrder(sortOrder: SortOrder) {
        dataStore.edit { it[Keys.DEFAULT_SORT_ORDER] = sortOrder.name }
    }

    suspend fun setClipboardRetentionDays(days: Int) {
        dataStore.edit { it[Keys.CLIPBOARD_RETENTION_DAYS] = days.coerceAtLeast(0) }
    }

    suspend fun setCompactViewEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.COMPACT_VIEW_ENABLED] = enabled }
    }

    suspend fun setShowPinnedSectionOnHome(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_PINNED_SECTION_ON_HOME] = show }
    }

    suspend fun setShowRecentSectionOnHome(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_RECENT_SECTION_ON_HOME] = show }
    }

    suspend fun setSearchHistoryEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SEARCH_HISTORY_ENABLED] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_UNLOCK_ENABLED] = enabled }
    }

    suspend fun setVaultEntryLocation(location: VaultEntryLocation) {
        dataStore.edit { it[Keys.VAULT_ENTRY_LOCATION] = location.name }
    }

    suspend fun setVaultGestureShortcut(shortcut: VaultGestureShortcut) {
        dataStore.edit { it[Keys.VAULT_GESTURE_SHORTCUT] = shortcut.name }
    }

    suspend fun setAutoLockOnBackground(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_LOCK_ON_BACKGROUND] = enabled }
    }

    suspend fun setInactivityLockTimeoutSeconds(seconds: Int) {
        dataStore.edit { it[Keys.INACTIVITY_LOCK_TIMEOUT_SECONDS] = seconds.coerceAtLeast(0) }
    }

    suspend fun setSecureScreenInVault(enabled: Boolean) {
        dataStore.edit { it[Keys.SECURE_SCREEN_IN_VAULT] = enabled }
    }

    suspend fun setScheduledBackupEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SCHEDULED_BACKUP_ENABLED] = enabled }
    }

    suspend fun setScheduledBackupFrequencyHours(hours: Int) {
        dataStore.edit { it[Keys.SCHEDULED_BACKUP_FREQUENCY_HOURS] = hours.coerceAtLeast(12) }
    }

    suspend fun setScheduledBackupDestination(treeUri: String?, displayLabel: String?) {
        dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.SCHEDULED_BACKUP_TREE_URI)
                prefs.remove(Keys.SCHEDULED_BACKUP_TREE_LABEL)
            } else {
                prefs[Keys.SCHEDULED_BACKUP_TREE_URI] = treeUri
                if (!displayLabel.isNullOrBlank()) {
                    prefs[Keys.SCHEDULED_BACKUP_TREE_LABEL] = displayLabel
                } else {
                    prefs.remove(Keys.SCHEDULED_BACKUP_TREE_LABEL)
                }
            }
        }
    }

    suspend fun setScheduledBackupRequireBatteryNotLow(required: Boolean) {
        dataStore.edit { it[Keys.SCHEDULED_BACKUP_REQUIRE_BATTERY_NOT_LOW] = required }
    }

    suspend fun recordLastBackupResult(timestampMillis: Long, status: String, succeeded: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_TIMESTAMP_MILLIS] = timestampMillis
            prefs[Keys.LAST_BACKUP_STATUS] = status
            prefs[Keys.LAST_BACKUP_SUCCEEDED] = succeeded
        }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SORT_ORDER = stringPreferencesKey("default_sort_order")
        val CLIPBOARD_RETENTION_DAYS = intPreferencesKey("clipboard_retention_days")
        val COMPACT_VIEW_ENABLED = booleanPreferencesKey("compact_view_enabled")
        val SHOW_PINNED_SECTION_ON_HOME = booleanPreferencesKey("show_pinned_section_on_home")
        val SHOW_RECENT_SECTION_ON_HOME = booleanPreferencesKey("show_recent_section_on_home")
        val SEARCH_HISTORY_ENABLED = booleanPreferencesKey("search_history_enabled")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        val VAULT_ENTRY_LOCATION = stringPreferencesKey("vault_entry_location")
        val VAULT_GESTURE_SHORTCUT = stringPreferencesKey("vault_gesture_shortcut")
        val AUTO_LOCK_ON_BACKGROUND = booleanPreferencesKey("auto_lock_on_background")
        val INACTIVITY_LOCK_TIMEOUT_SECONDS = intPreferencesKey("inactivity_lock_timeout_seconds")
        val SECURE_SCREEN_IN_VAULT = booleanPreferencesKey("secure_screen_in_vault")
        val SCHEDULED_BACKUP_ENABLED = booleanPreferencesKey("scheduled_backup_enabled")
        val SCHEDULED_BACKUP_FREQUENCY_HOURS = intPreferencesKey("scheduled_backup_frequency_hours")
        val SCHEDULED_BACKUP_TREE_URI = stringPreferencesKey("scheduled_backup_tree_uri")
        val SCHEDULED_BACKUP_TREE_LABEL = stringPreferencesKey("scheduled_backup_tree_label")
        val SCHEDULED_BACKUP_REQUIRE_BATTERY_NOT_LOW = booleanPreferencesKey("scheduled_backup_require_battery_not_low")
        val LAST_BACKUP_TIMESTAMP_MILLIS = longPreferencesKey("last_backup_timestamp_millis")
        val LAST_BACKUP_STATUS = stringPreferencesKey("last_backup_status")
        val LAST_BACKUP_SUCCEEDED = booleanPreferencesKey("last_backup_succeeded")
    }
}
