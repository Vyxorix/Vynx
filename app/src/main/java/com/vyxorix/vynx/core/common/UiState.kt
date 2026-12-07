package com.vyxorix.vynx.core.common

/**
 * Standard asynchronous UI state wrapper for VYNX screens.
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Ready<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
