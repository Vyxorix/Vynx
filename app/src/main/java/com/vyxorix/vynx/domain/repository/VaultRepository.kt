package com.vyxorix.vynx.domain.repository

import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy
import com.vyxorix.vynx.domain.model.VaultBackupPreview
import com.vyxorix.vynx.domain.model.VaultImportResult
import com.vyxorix.vynx.domain.model.VaultItem
import kotlinx.coroutines.flow.Flow

/**
 * Authenticated repository boundary for VYNX's Private Vault.
 *
 * Unauthenticated calls to read, write, move, decrypt, export, or import Vault items MUST
 * throw [com.vyxorix.vynx.domain.model.VaultLockedException].
 */
interface VaultRepository {

    fun observeVaultItems(): Flow<List<VaultItem>>

    fun observeEncryptedCount(): Flow<Int>

    suspend fun getVaultItemById(id: String): VaultItem?

    suspend fun saveVaultItem(
        id: String?,
        title: String,
        textContent: String,
        contentType: ContentType,
        contentFormat: NoteFormat = NoteFormat.PLAIN,
        languageLabel: String? = null,
        pinned: Boolean = false
    ): VaultItem

    suspend fun importVaultAttachment(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        title: String? = null
    ): VaultItem

    suspend fun decryptAttachmentBytes(item: VaultItem): ByteArray

    suspend fun togglePinned(id: String, pinned: Boolean)

    suspend fun deleteVaultItem(id: String)

    suspend fun moveOrdinaryItemToVault(ordinaryItemId: String): VaultItem

    suspend fun moveVaultItemToOrdinaryWorkspace(vaultItemId: String): String

    suspend fun exportEncryptedBackup(passphrase: CharArray, appVersion: String): String

    suspend fun previewEncryptedBackup(passphrase: CharArray, envelopeJson: String): VaultBackupPreview

    suspend fun importEncryptedBackup(
        passphrase: CharArray,
        envelopeJson: String,
        conflictStrategy: RestoreConflictStrategy = RestoreConflictStrategy.SKIP_EXISTING
    ): VaultImportResult
}
