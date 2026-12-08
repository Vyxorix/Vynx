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

package com.vyxorix.vynx.feature

import com.vyxorix.vynx.core.common.UiState
import com.vyxorix.vynx.domain.model.DashboardSummary
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.WorkspaceRepository
import com.vyxorix.vynx.feature.home.HomeViewModel
import com.vyxorix.vynx.feature.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsAndHomeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun settingsViewModelUpdatesThemeAndRetention() = runTest {
        val prefsRepo = FakeUserPreferencesRepository()
        val viewModel = SettingsViewModel(prefsRepo)
        val collectJob = launch(testDispatcher) { viewModel.uiState.collect {} }

        viewModel.updateThemeMode(ThemeMode.DARK)
        viewModel.updateDefaultSortOrder(SortOrder.CREATED_DESC)
        viewModel.updateClipboardRetentionDays(7)

        val state = viewModel.uiState.first { it is UiState.Ready } as UiState.Ready
        assertEquals(ThemeMode.DARK, state.data.themeMode)
        assertEquals(SortOrder.CREATED_DESC, state.data.defaultSortOrder)
        assertEquals(7, state.data.clipboardRetentionDays)

        collectJob.cancel()
    }

    @Test
    fun homeViewModelCombinesSummaryAndPreferences() = runTest {
        val prefsRepo = FakeUserPreferencesRepository()
        val workspaceRepo = FakeWorkspaceRepository(
            DashboardSummary(totalActiveItems = 4, totalCollections = 2, totalTags = 3)
        )
        val viewModel = HomeViewModel(workspaceRepo, prefsRepo)
        val collectJob = launch(testDispatcher) { viewModel.uiState.collect {} }

        val state = viewModel.uiState.first { it is UiState.Ready } as UiState.Ready
        assertTrue(state.data.summary.totalActiveItems == 4)
        assertEquals(2, state.data.summary.totalCollections)
        assertEquals(ThemeMode.SYSTEM, state.data.preferences.themeMode)

        collectJob.cancel()
    }
}

class FakeUserPreferencesRepository : UserPreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())
    override val userPreferences: Flow<UserPreferences> = state

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        state.value = state.value.copy(themeMode = themeMode)
    }

    override suspend fun setDefaultSortOrder(sortOrder: SortOrder) {
        state.value = state.value.copy(defaultSortOrder = sortOrder)
    }

    override suspend fun setClipboardRetentionDays(days: Int) {
        state.value = state.value.copy(clipboardRetentionDays = days)
    }

    override suspend fun setCompactViewEnabled(enabled: Boolean) {
        state.value = state.value.copy(compactViewEnabled = enabled)
    }

    override suspend fun setShowPinnedSectionOnHome(show: Boolean) {
        state.value = state.value.copy(showPinnedSectionOnHome = show)
    }

    override suspend fun setShowRecentSectionOnHome(show: Boolean) {
        state.value = state.value.copy(showRecentSectionOnHome = show)
    }

    override suspend fun setSearchHistoryEnabled(enabled: Boolean) {
        state.value = state.value.copy(searchHistoryEnabled = enabled)
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        state.value = state.value.copy(appLockEnabled = enabled)
    }

    override suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        state.value = state.value.copy(biometricUnlockEnabled = enabled)
    }

    override suspend fun setVaultEntryLocation(location: VaultEntryLocation) {
        state.value = state.value.copy(vaultEntryLocation = location)
    }

    override suspend fun setVaultGestureShortcut(shortcut: VaultGestureShortcut) {
        state.value = state.value.copy(vaultGestureShortcut = shortcut)
    }

    override suspend fun setAutoLockOnBackground(enabled: Boolean) {
        state.value = state.value.copy(autoLockOnBackground = enabled)
    }

    override suspend fun setInactivityLockTimeoutSeconds(seconds: Int) {
        state.value = state.value.copy(inactivityLockTimeoutSeconds = seconds)
    }

    override suspend fun setSecureScreenInVault(enabled: Boolean) {
        state.value = state.value.copy(secureScreenInVault = enabled)
    }

    override suspend fun setScheduledBackupEnabled(enabled: Boolean) {
        state.value = state.value.copy(scheduledBackupEnabled = enabled)
    }

    override suspend fun setScheduledBackupFrequencyHours(hours: Int) {
        state.value = state.value.copy(scheduledBackupFrequencyHours = hours)
    }

    override suspend fun setScheduledBackupDestination(treeUri: String?, displayLabel: String?) {
        state.value = state.value.copy(
            scheduledBackupTreeUri = treeUri,
            scheduledBackupTreeLabel = displayLabel
        )
    }

    override suspend fun setScheduledBackupRequireBatteryNotLow(required: Boolean) {
        state.value = state.value.copy(scheduledBackupRequireBatteryNotLow = required)
    }

    override suspend fun recordLastBackupResult(
        timestampMillis: Long,
        status: String,
        succeeded: Boolean
    ) {
        state.value = state.value.copy(
            lastBackupTimestampMillis = timestampMillis,
            lastBackupStatus = status,
            lastBackupSucceeded = succeeded
        )
    }
}

class FakeWorkspaceRepository(
    initialSummary: DashboardSummary = DashboardSummary()
) : WorkspaceRepository {
    private val summary = MutableStateFlow(initialSummary)

    override fun observeDashboardSummary(limit: Int): Flow<DashboardSummary> = summary
    override fun observeActiveItemCount(): Flow<Int> = summary.map { it.totalActiveItems }
    override fun observeCollectionCount(): Flow<Int> = summary.map { it.totalCollections }
}
