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

package com.vyxorix.vynx.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.core.common.UiState
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for the Settings shell backed by DataStore.
 */
class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<UiState<UserPreferences>> = preferencesRepository.userPreferences
        .map<UserPreferences, UiState<UserPreferences>> { UiState.Ready(it) }
        .catch { throwable ->
            emit(UiState.Error(throwable.message ?: "Unable to read preferences."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(themeMode)
        }
    }

    fun updateDefaultSortOrder(sortOrder: SortOrder) {
        viewModelScope.launch {
            preferencesRepository.setDefaultSortOrder(sortOrder)
        }
    }

    fun updateClipboardRetentionDays(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setClipboardRetentionDays(days)
        }
    }

    fun updateCompactView(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCompactViewEnabled(enabled)
        }
    }

    fun updateShowPinnedSection(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowPinnedSectionOnHome(show)
        }
    }

    fun updateShowRecentSection(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowRecentSectionOnHome(show)
        }
    }

    fun updateSearchHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSearchHistoryEnabled(enabled)
        }
    }

    fun updateAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAppLockEnabled(enabled)
        }
    }

    fun updateBiometricUnlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBiometricUnlockEnabled(enabled)
        }
    }

    fun updateVaultEntryLocation(location: VaultEntryLocation) {
        viewModelScope.launch {
            preferencesRepository.setVaultEntryLocation(location)
        }
    }

    fun updateVaultGestureShortcut(shortcut: VaultGestureShortcut) {
        viewModelScope.launch {
            preferencesRepository.setVaultGestureShortcut(shortcut)
        }
    }

    fun updateAutoLockOnBackground(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoLockOnBackground(enabled)
        }
    }

    fun updateInactivityTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            preferencesRepository.setInactivityLockTimeoutSeconds(seconds)
        }
    }

    fun updateSecureScreenInVault(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSecureScreenInVault(enabled)
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferencesRepository) as T
        }
    }
}
