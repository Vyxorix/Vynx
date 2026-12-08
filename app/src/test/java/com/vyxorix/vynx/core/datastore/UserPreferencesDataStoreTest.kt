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

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vyxorix.vynx.domain.model.SortOrder
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UserPreferencesDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaultsAreLoadedWhenStoreIsEmpty() = runTest {
        val file = tempFolder.newFile("prefs_default.preferences_pb")
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        val prefs = UserPreferencesDataStore(dataStore)

        val current = prefs.preferences.first()
        assertEquals(ThemeMode.SYSTEM, current.themeMode)
        assertEquals(SortOrder.UPDATED_DESC, current.defaultSortOrder)
        assertEquals(UserPreferences.DEFAULT_CLIPBOARD_RETENTION_DAYS, current.clipboardRetentionDays)
        assertFalse(current.compactViewEnabled)
        assertTrue(current.showPinnedSectionOnHome)
        assertTrue(current.showRecentSectionOnHome)
        assertTrue(current.searchHistoryEnabled)

        job.cancelAndJoin()
    }

    @Test
    fun preferencesPersistAcrossDataStoreInstances() = runTest {
        val file = tempFolder.newFile("prefs_persist.preferences_pb")

        val job1 = SupervisorJob()
        val scope1 = CoroutineScope(job1 + Dispatchers.IO)
        val store1 = UserPreferencesDataStore(
            PreferenceDataStoreFactory.create(scope = scope1) { file }
        )
        store1.setThemeMode(ThemeMode.DARK)
        store1.setDefaultSortOrder(SortOrder.TITLE_ASC)
        store1.setClipboardRetentionDays(UserPreferences.RETENTION_FOREVER_DAYS)
        store1.setCompactViewEnabled(true)
        store1.setShowPinnedSectionOnHome(false)
        store1.setShowRecentSectionOnHome(false)
        store1.setSearchHistoryEnabled(false)
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val scope2 = CoroutineScope(job2 + Dispatchers.IO)
        val store2 = UserPreferencesDataStore(
            PreferenceDataStoreFactory.create(scope = scope2) { file }
        )
        val reloaded = store2.preferences.first()
        assertEquals(ThemeMode.DARK, reloaded.themeMode)
        assertEquals(SortOrder.TITLE_ASC, reloaded.defaultSortOrder)
        assertEquals(UserPreferences.RETENTION_FOREVER_DAYS, reloaded.clipboardRetentionDays)
        assertTrue(reloaded.compactViewEnabled)
        assertFalse(reloaded.showPinnedSectionOnHome)
        assertFalse(reloaded.showRecentSectionOnHome)
        assertFalse(reloaded.searchHistoryEnabled)
        job2.cancelAndJoin()
    }
}
