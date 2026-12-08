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

package com.vyxorix.vynx.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.security.UnlockOutcome
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.VaultBackupPreview
import com.vyxorix.vynx.domain.model.VaultItem
import com.vyxorix.vynx.domain.model.VaultLockState
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.VaultRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

data class VaultUiState(
    val lockState: VaultLockState = VaultLockState.UNCONFIGURED,
    val isVaultDoorUnlocked: Boolean = false,
    val items: List<VaultItem> = emptyList(),
    val searchQuery: String = "",
    val ordinaryItemsForMove: List<WorkspaceEntry> = emptyList(),
    val biometricEnabled: Boolean = false,
    val hasBiometricKeyWrapped: Boolean = false,
    val authError: String? = null,
    val lockoutRemainingSeconds: Long = 0L,
    val isBusy: Boolean = false,
    val pendingBackupImport: Pair<String, VaultBackupPreview>? = null,
    val viewedAttachment: Pair<VaultItem, ByteArray>? = null
) {
    val visibleItems: List<VaultItem>
        get() {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return items
            return items.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.textContent.lowercase().contains(q) ||
                    (item.languageLabel?.lowercase()?.contains(q) == true) ||
                    (item.attachment?.fileName?.lowercase()?.contains(q) == true)
            }
        }
}

sealed interface VaultUiEvent {
    data class ShowMessage(val message: String) : VaultUiEvent
    data class ExportReady(val encryptedPayload: String) : VaultUiEvent
}

/**
 * ViewModel driving Private Vault authentication, encrypted item CRUD, attachment decryption,
 * workspace <-> Vault transfers, and encrypted backup export/import.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModel(
    private val sessionManager: VaultSessionManager,
    private val vaultRepository: VaultRepository,
    private val organizationRepository: WorkspaceOrganizationRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val authStatus = MutableStateFlow<Pair<String?, Long>>(null to sessionManager.lockoutRemainingMillis())
    private val isBusy = MutableStateFlow(false)
    private val pendingBackupImport = MutableStateFlow<Pair<String, VaultBackupPreview>?>(null)
    private val viewedAttachment = MutableStateFlow<Pair<VaultItem, ByteArray>?>(null)

    private val _events = MutableSharedFlow<VaultUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<VaultUiEvent> = _events.asSharedFlow()

    private val ordinaryWorkspaceItemsFlow = sessionManager.lockState.flatMapLatest { lock ->
        if (lock == VaultLockState.UNLOCKED) {
            organizationRepository.observeEntries()
        } else {
            flowOf(emptyList())
        }
    }

    private val vaultMetaFlow = combine(
        searchQuery,
        authStatus,
        isBusy,
        pendingBackupImport,
        viewedAttachment
    ) { query, auth, busy, backupPreview, attachment ->
        VaultTransientState(
            searchQuery = query,
            authError = auth.first,
            lockoutSeconds = ((auth.second + 999L) / 1_000L).coerceAtLeast(0L),
            isBusy = busy,
            pendingBackupImport = backupPreview,
            viewedAttachment = attachment
        )
    }

    val uiState: StateFlow<VaultUiState> = combine(
        combine(sessionManager.lockState, sessionManager.vaultDoorUnlocked) { lock, doorUnlocked ->
            lock to doorUnlocked
        },
        vaultRepository.observeVaultItems(),
        ordinaryWorkspaceItemsFlow,
        preferencesRepository.userPreferences,
        vaultMetaFlow
    ) { lockPair, items, ordinaryItems, prefs, transient ->
        val (lockState, doorUnlocked) = lockPair
        VaultUiState(
            lockState = lockState,
            isVaultDoorUnlocked = lockState == VaultLockState.UNLOCKED && doorUnlocked,
            items = if (lockState == VaultLockState.UNLOCKED && doorUnlocked) items else emptyList(),
            searchQuery = if (lockState == VaultLockState.UNLOCKED && doorUnlocked) transient.searchQuery else "",
            ordinaryItemsForMove = if (lockState == VaultLockState.UNLOCKED && doorUnlocked) ordinaryItems else emptyList(),
            biometricEnabled = prefs.biometricUnlockEnabled,
            hasBiometricKeyWrapped = sessionManager.hasBiometricKeyWrapped,
            authError = transient.authError,
            lockoutRemainingSeconds = transient.lockoutSeconds,
            isBusy = transient.isBusy,
            pendingBackupImport = if (lockState == VaultLockState.UNLOCKED && doorUnlocked) transient.pendingBackupImport else null,
            viewedAttachment = if (lockState == VaultLockState.UNLOCKED && doorUnlocked) transient.viewedAttachment else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VaultUiState(
            lockState = sessionManager.lockState.value,
            isVaultDoorUnlocked = sessionManager.lockState.value == VaultLockState.UNLOCKED &&
                sessionManager.vaultDoorUnlocked.value,
            hasBiometricKeyWrapped = sessionManager.hasBiometricKeyWrapped
        )
    )

    fun clearAuthError() {
        authStatus.value = null to ((sessionManager.lockoutRemainingMillis() + 999L) / 1_000L)
    }

    fun setupCredential(
        credentialChars: CharArray,
        confirmChars: CharArray,
        forVaultDoor: Boolean = true
    ) {
        if (!credentialChars.contentEquals(confirmChars)) {
            credentialChars.fill('\u0000')
            confirmChars.fill('\u0000')
            authStatus.value = "Passwords/PINs do not match." to 0L
            return
        }
        confirmChars.fill('\u0000')

        viewModelScope.launch {
            isBusy.value = true
            val outcome = withContext(dispatchers.default) {
                sessionManager.setupCredential(credentialChars, forVaultDoor = forVaultDoor)
            }
            isBusy.value = false
            handleUnlockOutcome(outcome)
        }
    }

    fun unlockWithPassword(credentialChars: CharArray, forVaultDoor: Boolean = true) {
        viewModelScope.launch {
            isBusy.value = true
            val outcome = withContext(dispatchers.default) {
                sessionManager.unlockWithPassword(credentialChars, forVaultDoor = forVaultDoor)
            }
            isBusy.value = false
            handleUnlockOutcome(outcome)
        }
    }

    fun changeCredential(currentChars: CharArray, newChars: CharArray, confirmChars: CharArray) {
        if (!newChars.contentEquals(confirmChars)) {
            currentChars.fill('\u0000')
            newChars.fill('\u0000')
            confirmChars.fill('\u0000')
            viewModelScope.launch {
                _events.emit(VaultUiEvent.ShowMessage("New passwords/PINs do not match."))
            }
            return
        }
        confirmChars.fill('\u0000')

        viewModelScope.launch {
            isBusy.value = true
            val outcome = withContext(dispatchers.default) {
                sessionManager.changeCredential(currentChars, newChars)
            }
            isBusy.value = false
            when (outcome) {
                UnlockOutcome.Unlocked -> _events.emit(VaultUiEvent.ShowMessage("Vault password updated."))
                is UnlockOutcome.InvalidCredential ->
                    _events.emit(VaultUiEvent.ShowMessage("Current password/PIN incorrect."))
                is UnlockOutcome.LockedOut ->
                    _events.emit(VaultUiEvent.ShowMessage("Locked out. Wait ${((outcome.retryAfterMillis + 999L) / 1_000L)}s."))
                UnlockOutcome.NotConfigured ->
                    _events.emit(VaultUiEvent.ShowMessage("Set up a Vault password first."))
                is UnlockOutcome.Error ->
                    _events.emit(VaultUiEvent.ShowMessage(outcome.message))
            }
        }
    }

    fun prepareBiometricUnlockCipher(): Cipher? = sessionManager.prepareBiometricUnlockCipher()

    fun completeBiometricUnlock(cipher: Cipher, forVaultDoor: Boolean = true) {
        viewModelScope.launch {
            val outcome = withContext(dispatchers.default) {
                sessionManager.completeBiometricUnlock(cipher, forVaultDoor = forVaultDoor)
            }
            handleUnlockOutcome(outcome)
        }
    }

    fun exitVaultDoor(keepAppSessionUnlocked: Boolean) {
        viewedAttachment.value?.second?.fill(0)
        viewedAttachment.value = null
        pendingBackupImport.value = null
        searchQuery.value = ""
        authStatus.value = null to sessionManager.lockoutRemainingMillis()
        sessionManager.closeVaultDoor(keepAppSessionUnlocked = keepAppSessionUnlocked)
    }

    fun prepareBiometricEnrollmentCipher(): Cipher? = sessionManager.prepareBiometricEnrollmentCipher()

    fun completeBiometricEnrollment(cipher: Cipher) {
        viewModelScope.launch {
            val ok = withContext(dispatchers.default) {
                sessionManager.completeBiometricEnrollment(cipher)
            }
            if (ok) {
                preferencesRepository.setBiometricUnlockEnabled(true)
                _events.emit(VaultUiEvent.ShowMessage("Biometric unlock enabled for Vault"))
            } else {
                _events.emit(VaultUiEvent.ShowMessage("Could not wrap Vault key with biometrics"))
            }
        }
    }

    fun lockVault() {
        viewedAttachment.value?.second?.fill(0)
        viewedAttachment.value = null
        pendingBackupImport.value = null
        searchQuery.value = ""
        sessionManager.lock()
        authStatus.value = null to 0L
    }

    fun suppressNextBackgroundAutoLock() {
        sessionManager.suppressNextBackgroundAutoLock()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun saveVaultItem(
        id: String?,
        title: String,
        textContent: String,
        contentType: ContentType,
        contentFormat: NoteFormat,
        languageLabel: String?
    ) {
        viewModelScope.launch {
            runCatching {
                vaultRepository.saveVaultItem(
                    id = id,
                    title = title,
                    textContent = textContent,
                    contentType = contentType,
                    contentFormat = contentFormat,
                    languageLabel = languageLabel
                )
            }.onSuccess {
                _events.emit(VaultUiEvent.ShowMessage("Encrypted and saved in Vault"))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Unable to save Vault item"))
            }
        }
    }

    fun importAttachment(fileName: String, mimeType: String, bytes: ByteArray) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                vaultRepository.importVaultAttachment(
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes
                )
            }.onSuccess {
                _events.emit(VaultUiEvent.ShowMessage("Encrypted attachment imported"))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Import failed"))
            }
            isBusy.value = false
        }
    }

    fun openAttachment(item: VaultItem) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                vaultRepository.decryptAttachmentBytes(item)
            }.onSuccess { bytes ->
                viewedAttachment.value?.second?.fill(0)
                viewedAttachment.value = item to bytes
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Unable to decrypt attachment"))
            }
            isBusy.value = false
        }
    }

    fun closeAttachmentViewer() {
        viewedAttachment.value?.second?.fill(0)
        viewedAttachment.value = null
    }

    fun togglePinned(item: VaultItem) {
        viewModelScope.launch {
            runCatching {
                vaultRepository.togglePinned(item.id, !item.pinned)
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Action failed"))
            }
        }
    }

    fun deleteVaultItem(id: String) {
        viewModelScope.launch {
            runCatching {
                vaultRepository.deleteVaultItem(id)
            }.onSuccess {
                _events.emit(VaultUiEvent.ShowMessage("Removed permanently from Vault"))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Delete failed"))
            }
        }
    }

    fun moveOrdinaryItemToVault(ordinaryItemId: String) {
        viewModelScope.launch {
            runCatching {
                vaultRepository.moveOrdinaryItemToVault(ordinaryItemId)
            }.onSuccess {
                _events.emit(VaultUiEvent.ShowMessage("Moved to Private Vault"))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Move failed"))
            }
        }
    }

    fun moveVaultItemToOrdinaryWorkspace(vaultItemId: String) {
        viewModelScope.launch {
            runCatching {
                vaultRepository.moveVaultItemToOrdinaryWorkspace(vaultItemId)
            }.onSuccess {
                _events.emit(VaultUiEvent.ShowMessage("Moved to ordinary workspace"))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Move failed"))
            }
        }
    }

    fun createEncryptedExport(passphrase: CharArray, appVersion: String) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                vaultRepository.exportEncryptedBackup(passphrase, appVersion)
            }.onSuccess { envelopeJson ->
                _events.emit(VaultUiEvent.ExportReady(envelopeJson))
            }.onFailure { error ->
                _events.emit(VaultUiEvent.ShowMessage(error.message ?: "Export failed"))
            }
            isBusy.value = false
        }
    }

    fun previewEncryptedImport(passphrase: CharArray, envelopeJson: String) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                vaultRepository.previewEncryptedBackup(passphrase.copyOf(), envelopeJson)
            }.onSuccess { preview ->
                pendingBackupImport.value = envelopeJson to preview
            }.onFailure { error ->
                passphrase.fill('\u0000')
                _events.emit(
                    VaultUiEvent.ShowMessage(
                        error.message ?: "Incorrect passphrase or corrupted backup file"
                    )
                )
            }
            isBusy.value = false
        }
    }

    fun confirmImportEncryptedBackup(passphrase: CharArray, envelopeJson: String) {
        viewModelScope.launch {
            isBusy.value = true
            runCatching {
                vaultRepository.importEncryptedBackup(passphrase, envelopeJson)
            }.onSuccess { result ->
                pendingBackupImport.value = null
                _events.emit(
                    VaultUiEvent.ShowMessage(
                        "Imported ${result.importedItems} items (${result.skippedDuplicates} duplicates skipped)"
                    )
                )
            }.onFailure { error ->
                _events.emit(
                    VaultUiEvent.ShowMessage(
                        error.message ?: "Import failed — existing Vault preserved"
                    )
                )
            }
            isBusy.value = false
        }
    }

    fun dismissBackupPreview() {
        pendingBackupImport.value = null
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(VaultUiEvent.ShowMessage(message))
        }
    }

    private fun handleUnlockOutcome(outcome: UnlockOutcome) {
        when (outcome) {
            UnlockOutcome.Unlocked -> {
                authStatus.value = null to 0L
            }
            is UnlockOutcome.InvalidCredential -> {
                authStatus.value =
                    "Incorrect password/PIN (${outcome.attemptsRemainingBeforeLockout} attempts before cooldown)." to 0L
            }
            is UnlockOutcome.LockedOut -> {
                val secs = ((outcome.retryAfterMillis + 999L) / 1_000L).coerceAtLeast(1L)
                authStatus.value = "Too many failed attempts. Wait ${secs}s before retrying." to secs
            }
            UnlockOutcome.NotConfigured -> {
                authStatus.value = "Configure a Vault password or PIN first." to 0L
            }
            is UnlockOutcome.Error -> {
                authStatus.value = outcome.message to 0L
            }
        }
    }

    private data class VaultTransientState(
        val searchQuery: String,
        val authError: String?,
        val lockoutSeconds: Long,
        val isBusy: Boolean,
        val pendingBackupImport: Pair<String, VaultBackupPreview>?,
        val viewedAttachment: Pair<VaultItem, ByteArray>?
    )

    class Factory(
        private val sessionManager: VaultSessionManager,
        private val vaultRepository: VaultRepository,
        private val organizationRepository: WorkspaceOrganizationRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val dispatchers: DispatcherProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VaultViewModel(
                sessionManager = sessionManager,
                vaultRepository = vaultRepository,
                organizationRepository = organizationRepository,
                preferencesRepository = preferencesRepository,
                dispatchers = dispatchers
            ) as T
        }
    }
}
