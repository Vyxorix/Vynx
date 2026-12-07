package com.vyxorix.clyro.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.clyro.core.common.UiState
import com.vyxorix.clyro.domain.model.DashboardSummary
import com.vyxorix.clyro.domain.model.UserPreferences
import com.vyxorix.clyro.domain.repository.UserPreferencesRepository
import com.vyxorix.clyro.domain.repository.WorkspaceRepository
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
