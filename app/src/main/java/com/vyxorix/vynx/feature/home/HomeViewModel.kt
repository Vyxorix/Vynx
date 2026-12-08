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

package com.vyxorix.vynx.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.core.common.UiState
import com.vyxorix.vynx.domain.model.DashboardSummary
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.WorkspaceRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiData(
    val summary: DashboardSummary,
    val preferences: UserPreferences
)

/**
 * ViewModel for the Home dashboard shell backed by Room and DataStore streams.
 */
class HomeViewModel(
    workspaceRepository: WorkspaceRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<UiState<HomeUiData>> = combine(
        workspaceRepository.observeDashboardSummary(),
        preferencesRepository.userPreferences
    ) { summary, preferences ->
        UiState.Ready(HomeUiData(summary = summary, preferences = preferences)) as UiState<HomeUiData>
    }
        .catch { throwable ->
            emit(UiState.Error(throwable.message ?: "Failed to load dashboard state."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading
        )

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(workspaceRepository, preferencesRepository) as T
        }
    }
}
