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

package com.vyxorix.vynx.feature.backup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.domain.model.BackupExportResult
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupPassphraseRequiredException
import com.vyxorix.vynx.domain.model.BackupPreview
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.RestoreResult
import com.vyxorix.vynx.domain.repository.BackupRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.platform.backup.BackupScheduler
import com.vyxorix.vynx.platform.backup.SafBackupDocumentHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

data class BackupUiState(
    val isBusy: Boolean = false,
    val needsPassphraseForRestore: Boolean = false,
    val restorePassphraseError: String? = null,
    val pendingPreview: BackupPreview? = null,
    val lastExportResult: BackupExportResult? = null
)

sealed interface BackupUiEvent {
    data class ShowMessage(val message: String) : BackupUiEvent
    data object RefreshWidget : BackupUiEvent
}

/**
 * Coordinates manual encrypted/ZIP backup exports with write verification, safe restore previews,
 * atomic conflict-aware restoration, and WorkManager scheduled backup controls.
 */
class BackupViewModel(
    private val backupRepository: BackupRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<BackupUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BackupUiEvent> = _events.asSharedFlow()

    private var pendingRestoreBytes: ByteArray? = null
    private var verifiedRestorePassphrase: CharArray? = null

    fun exportAndVerify(
        formatMode: BackupFormatMode,
        appVersion: String,
        includeVault: Boolean,
        passphrase: CharArray?,
        openOutput: () -> OutputStream?,
        openInputForVerification: () -> InputStream?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val result = backupRepository.exportAndVerifyBackup(
                    formatMode = formatMode,
                    appVersion = appVersion,
                    includeVault = includeVault,
                    passphrase = passphrase,
                    openOutput = openOutput,
                    openInputForVerification = openInputForVerification
                )
                val now = timeProvider.nowMillis()
                val summaryMsg = buildString {
                    append("Verified backup: ${result.itemCount} items, ")
                    append("${result.collectionCount} collections, ")
                    append("${result.attachmentCount} attachments")
                    if (result.vaultIncluded) {
                        append(", ${result.vaultItemCount} Vault items")
                    }
                }
                preferencesRepository.recordLastBackupResult(
                    timestampMillis = now,
                    status = summaryMsg,
                    succeeded = true
                )
                _uiState.update { it.copy(isBusy = false, lastExportResult = result) }
                _events.emit(BackupUiEvent.ShowMessage(summaryMsg))
            } catch (t: Throwable) {
                val errorMsg = t.message ?: "Backup export or verification failed."
                preferencesRepository.recordLastBackupResult(
                    timestampMillis = timeProvider.nowMillis(),
                    status = "Failed: $errorMsg",
                    succeeded = false
                )
                _uiState.update { it.copy(isBusy = false) }
                _events.emit(BackupUiEvent.ShowMessage("Backup failed: $errorMsg"))
            } finally {
                passphrase?.fill('\u0000')
            }
        }
    }

    fun inspectBackupForRestore(bytes: ByteArray, passphrase: CharArray? = null) {
        pendingRestoreBytes = bytes
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    restorePassphraseError = null
                )
            }
            val copyForPreview = passphrase?.copyOf()
            val copyToRetain = passphrase?.copyOf()
            passphrase?.fill('\u0000')

            try {
                val preview = backupRepository.previewBackup(bytes, copyForPreview)
                verifiedRestorePassphrase?.fill('\u0000')
                verifiedRestorePassphrase = copyToRetain
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        needsPassphraseForRestore = false,
                        restorePassphraseError = null,
                        pendingPreview = preview
                    )
                }
            } catch (_: BackupPassphraseRequiredException) {
                copyToRetain?.fill('\u0000')
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        needsPassphraseForRestore = true,
                        restorePassphraseError = null,
                        pendingPreview = null
                    )
                }
            } catch (t: Throwable) {
                copyToRetain?.fill('\u0000')
                val msg = t.message ?: "Invalid or corrupted backup file."
                if (_uiState.value.needsPassphraseForRestore) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            restorePassphraseError = msg
                        )
                    }
                } else {
                    clearPendingRestore()
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(BackupUiEvent.ShowMessage(msg))
                }
            } finally {
                copyForPreview?.fill('\u0000')
            }
        }
    }

    fun submitRestorePassphrase(passphrase: CharArray) {
        val bytes = pendingRestoreBytes ?: return
        inspectBackupForRestore(bytes, passphrase)
    }

    fun confirmRestore(
        conflictStrategy: RestoreConflictStrategy,
        applyPreferences: Boolean
    ) {
        val bytes = pendingRestoreBytes ?: return
        val passphraseCopy = verifiedRestorePassphrase?.copyOf()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val result: RestoreResult = backupRepository.restoreBackup(
                    backupBytes = bytes,
                    passphrase = passphraseCopy,
                    conflictStrategy = conflictStrategy,
                    applyPreferences = applyPreferences
                )
                clearPendingRestore()
                val msg = buildString {
                    append("Restored ${result.restoredItems} items, ${result.restoredCollections} collections")
                    if (result.restoredAttachments > 0) {
                        append(", ${result.restoredAttachments} attachments")
                    }
                    if (result.restoredVaultItems > 0) {
                        append(", ${result.restoredVaultItems} Vault items")
                    }
                    if (result.vaultSkippedBecauseLocked) {
                        append(" (Vault section skipped — unlock Vault first to import)")
                    }
                }
                _events.emit(BackupUiEvent.ShowMessage(msg))
                _events.emit(BackupUiEvent.RefreshWidget)
            } catch (t: Throwable) {
                _uiState.update { it.copy(isBusy = false) }
                _events.emit(
                    BackupUiEvent.ShowMessage(
                        "Restore aborted (existing data preserved): ${t.message ?: "Validation failed."}"
                    )
                )
            } finally {
                passphraseCopy?.fill('\u0000')
            }
        }
    }

    fun dismissRestore() {
        clearPendingRestore()
    }

    fun updateScheduledBackupEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            if (enabled && prefs.scheduledBackupTreeUri.isNullOrBlank()) {
                _events.emit(BackupUiEvent.ShowMessage("Select a backup folder first."))
                return@launch
            }
            preferencesRepository.setScheduledBackupEnabled(enabled)
            BackupScheduler.syncSchedule(
                context = context,
                enabled = enabled,
                frequencyHours = prefs.scheduledBackupFrequencyHours,
                requireBatteryNotLow = prefs.scheduledBackupRequireBatteryNotLow
            )
        }
    }

    fun updateScheduledFrequency(context: Context, hours: Int) {
        viewModelScope.launch {
            preferencesRepository.setScheduledBackupFrequencyHours(hours)
            val prefs = preferencesRepository.userPreferences.first()
            if (prefs.scheduledBackupEnabled) {
                BackupScheduler.syncSchedule(
                    context = context,
                    enabled = true,
                    frequencyHours = hours,
                    requireBatteryNotLow = prefs.scheduledBackupRequireBatteryNotLow
                )
            }
        }
    }

    fun updateScheduledBatteryConstraint(context: Context, requireBatteryNotLow: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setScheduledBackupRequireBatteryNotLow(requireBatteryNotLow)
            val prefs = preferencesRepository.userPreferences.first()
            if (prefs.scheduledBackupEnabled) {
                BackupScheduler.syncSchedule(
                    context = context,
                    enabled = true,
                    frequencyHours = prefs.scheduledBackupFrequencyHours,
                    requireBatteryNotLow = requireBatteryNotLow
                )
            }
        }
    }

    fun setScheduledBackupDestination(context: Context, treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(dispatchers.io) {
                    SafBackupDocumentHelper.takePersistableTreePermission(context, treeUri)
                    SafBackupDocumentHelper.resolveTreeDisplayName(context, treeUri)
                }
            }.onSuccess { label ->
                preferencesRepository.setScheduledBackupDestination(treeUri.toString(), label)
                _events.emit(BackupUiEvent.ShowMessage("Backup folder set: $label"))
            }.onFailure { err ->
                _events.emit(
                    BackupUiEvent.ShowMessage(
                        "Unable to access folder: ${err.message ?: "Permission denied."}"
                    )
                )
            }
        }
    }

    fun runScheduledBackupNow(context: Context) {
        viewModelScope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            if (prefs.scheduledBackupTreeUri.isNullOrBlank()) {
                _events.emit(BackupUiEvent.ShowMessage("Choose a backup folder first."))
                return@launch
            }
            BackupScheduler.triggerImmediateBackup(context)
            _events.emit(BackupUiEvent.ShowMessage("Scheduled backup queued in WorkManager."))
        }
    }

    private fun clearPendingRestore() {
        pendingRestoreBytes = null
        verifiedRestorePassphrase?.fill('\u0000')
        verifiedRestorePassphrase = null
        _uiState.update {
            it.copy(
                isBusy = false,
                needsPassphraseForRestore = false,
                restorePassphraseError = null,
                pendingPreview = null
            )
        }
    }

    override fun onCleared() {
        clearPendingRestore()
        super.onCleared()
    }

    class Factory(
        private val backupRepository: BackupRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val timeProvider: TimeProvider,
        private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BackupViewModel(backupRepository, preferencesRepository, timeProvider, dispatchers) as T
    }
}
