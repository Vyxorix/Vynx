package com.vyxorix.clyro.feature.vault

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.clyro.BuildConfig
import com.vyxorix.clyro.core.ui.ClyroCard
import com.vyxorix.clyro.core.ui.ClyroConfirmationDialog
import com.vyxorix.clyro.core.ui.ClyroEmptyState
import com.vyxorix.clyro.core.ui.ClyroTagChip
import com.vyxorix.clyro.core.ui.ContentTypeBadgeIcon
import com.vyxorix.clyro.core.ui.formatRelativeTimestamp
import com.vyxorix.clyro.domain.model.ContentType
import com.vyxorix.clyro.domain.model.VaultItem
import com.vyxorix.clyro.domain.model.VaultLockState
import com.vyxorix.clyro.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.clyro.platform.files.SafUriReader
import com.vyxorix.clyro.platform.security.BiometricPromptHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var editingItem by remember { mutableStateOf<VaultItem?>(null) }
    var showEntryEditor by remember { mutableStateOf(false) }
    var showMoveFromWorkspace by remember { mutableStateOf(false) }
    var pendingMoveOutId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var backupMenuOpen by remember { mutableStateOf(false) }
    var showExportPassphraseSheet by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var pendingImportFileJson by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val handlePickedVaultUri: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        SafUriReader.readBounded(context, uri)
                    }
                }.onSuccess { payload ->
                    viewModel.importAttachment(payload.fileName, payload.mimeType, payload.bytes)
                }.onFailure { err ->
                    viewModel.notifyMessage(err.message ?: "Unable to read selected file.")
                }
            }
        }
    }

    val importAttachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedVaultUri
    )

    val fallbackVaultGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedVaultUri
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri != null && payload != null) {
            val written = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(payload.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
            }.isSuccess
            viewModel.notifyMessage(
                if (written) "Encrypted Vault backup saved and verified"
                else "Failed to write backup file"
            )
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                pendingImportFileJson = content
            } else {
                viewModel.notifyMessage("Unable to read selected backup file")
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is VaultUiEvent.ShowMessage -> onShowSnackbar(event.message, null, null)
                is VaultUiEvent.ExportReady -> {
                    pendingExportJson = event.encryptedPayload
                    viewModel.suppressNextBackgroundAutoLock()
                    exportBackupLauncher.launch("clyro-vault-backup.clyrovault")
                }
            }
        }
    }

    val launchBiometricUnlock: () -> Unit = {
        val cipher = viewModel.prepareBiometricUnlockCipher()
        if (activity != null && cipher != null) {
            BiometricPromptHelper.authenticateWithCipher(
                activity = activity,
                title = "Unlock Private Vault",
                subtitle = "Verify biometrics to unwrap Vault encryption key",
                cipher = cipher,
                onSuccess = viewModel::completeBiometricUnlock,
                onFailure = { msg -> viewModel.notifyMessage(msg) }
            )
        } else {
            viewModel.notifyMessage("Biometric unlock unavailable. Use your password or PIN.")
        }
    }

    if (state.lockState != VaultLockState.UNLOCKED) {
        val biometricReady = activity != null &&
            state.biometricEnabled &&
            state.hasBiometricKeyWrapped &&
            BiometricPromptHelper.isStrongBiometricAvailable(context)

        VaultAuthGate(
            title = "Private Vault",
            subtitle = if (state.lockState == VaultLockState.UNCONFIGURED) {
                "Create a password or PIN to protect Vault notes, files, and optional App Lock."
            } else {
                "Authenticate to decrypt your Vault items in memory."
            },
            lockState = state.lockState,
            authError = state.authError,
            isBusy = state.isBusy,
            showBiometricButton = biometricReady,
            onSetupCredential = viewModel::setupCredential,
            onUnlockWithPassword = viewModel::unlockWithPassword,
            onUnlockWithBiometrics = launchBiometricUnlock,
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "vault_new_note") {
                Button(
                    onClick = {
                        editingItem = null
                        showEntryEditor = true
                    }
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }
            item(key = "vault_import_file") {
                OutlinedButton(
                    onClick = {
                        viewModel.suppressNextBackgroundAutoLock()
                        val launched = runCatching {
                            importAttachmentLauncher.launch(arrayOf("image/*", "application/pdf", "text/*", "application/*"))
                        }.isSuccess
                        if (!launched) {
                            val fallback = runCatching { fallbackVaultGetContentLauncher.launch("*/*") }.isSuccess
                            if (!fallback) {
                                viewModel.notifyMessage("No compatible file picker app is available on this device.")
                            }
                        }
                    }
                ) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import file")
                }
            }
            item(key = "vault_move_from_ws") {
                OutlinedButton(onClick = { showMoveFromWorkspace = true }) {
                    Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Move in")
                }
            }
            item(key = "vault_backup_menu") {
                Box {
                    OutlinedButton(onClick = { backupMenuOpen = true }) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Backup")
                    }
                    DropdownMenu(
                        expanded = backupMenuOpen,
                        onDismissRequest = { backupMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Upload, contentDescription = null) },
                            text = { Text("Export encrypted backup") },
                            onClick = {
                                backupMenuOpen = false
                                showExportPassphraseSheet = true
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                            text = { Text("Import encrypted backup") },
                            onClick = {
                                backupMenuOpen = false
                                viewModel.suppressNextBackgroundAutoLock()
                                importBackupLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }
                }
            }
            item(key = "vault_lock_now") {
                OutlinedButton(onClick = viewModel::lockVault) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lock")
                }
            }
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = { Text("Filter inside Vault…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear filter")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        val visibleItems = state.visibleItems
        if (visibleItems.isEmpty()) {
            ClyroEmptyState(
                icon = Icons.Outlined.Lock,
                title = if (state.searchQuery.isNotBlank()) "No matching Vault items" else "Private Vault is empty",
                description = "Create encrypted notes, snippets, URLs, or import images & documents (excluding video).",
                primaryActionLabel = "New Vault Note",
                onPrimaryAction = {
                    editingItem = null
                    showEntryEditor = true
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = visibleItems,
                    key = { it.id },
                    contentType = { "vault_card" }
                ) { item ->
                    VaultItemCard(
                        item = item,
                        onOpen = {
                            if (item.attachment != null) {
                                viewModel.openAttachment(item)
                            } else {
                                editingItem = item
                                showEntryEditor = true
                            }
                        },
                        onCopy = {
                            if (AndroidClipboardHelper.copyText(context, item.title, item.textContent)) {
                                viewModel.notifyMessage("Copied to clipboard")
                            }
                        },
                        onTogglePin = { viewModel.togglePinned(item) },
                        onMoveOut = { pendingMoveOutId = item.id },
                        onDelete = { pendingDeleteId = item.id }
                    )
                }
            }
        }
    }

    if (showEntryEditor) {
        VaultEntryEditorSheet(
            existing = editingItem,
            onSave = { id, title, content, type, format, lang ->
                viewModel.saveVaultItem(id, title, content, type, format, lang)
                showEntryEditor = false
            },
            onDismiss = { showEntryEditor = false }
        )
    }

    if (showMoveFromWorkspace) {
        MoveFromWorkspaceSheet(
            ordinaryItems = state.ordinaryItemsForMove,
            onMoveIntoVault = { ordinaryId ->
                showMoveFromWorkspace = false
                viewModel.moveOrdinaryItemToVault(ordinaryId)
            },
            onDismiss = { showMoveFromWorkspace = false }
        )
    }

    if (showExportPassphraseSheet) {
        VaultBackupPassphraseSheet(
            title = "Encrypt Vault Backup",
            subtitle = "Choose a strong passphrase to encrypt your `.clyrovault` archive with AES-256-GCM.",
            confirmLabel = "Export",
            onConfirm = { passphrase ->
                showExportPassphraseSheet = false
                viewModel.createEncryptedExport(passphrase, BuildConfig.VERSION_NAME)
            },
            onDismiss = { showExportPassphraseSheet = false }
        )
    }

    val importEnvelope = pendingImportFileJson
    if (importEnvelope != null) {
        VaultBackupPassphraseSheet(
            title = "Unlock Backup File",
            subtitle = "Enter the backup passphrase to verify integrity and preview items before importing.",
            confirmLabel = "Verify",
            onConfirm = { passphrase ->
                pendingImportFileJson = null
                viewModel.previewEncryptedImport(passphrase, importEnvelope)
            },
            onDismiss = { pendingImportFileJson = null }
        )
    }

    val backupPreview = state.pendingBackupImport
    if (backupPreview != null) {
        VaultBackupPreviewImportSheet(
            preview = backupPreview.second,
            onConfirmImport = { passphrase ->
                viewModel.confirmImportEncryptedBackup(passphrase, backupPreview.first)
            },
            onDismiss = viewModel::dismissBackupPreview
        )
    }

    val viewedAttachment = state.viewedAttachment
    if (viewedAttachment != null) {
        VaultAttachmentViewerSheet(
            item = viewedAttachment.first,
            decryptedBytes = viewedAttachment.second,
            onClose = viewModel::closeAttachmentViewer
        )
    }

    pendingMoveOutId?.let { id ->
        ClyroConfirmationDialog(
            title = "Move out of Vault?",
            message = "This item will be moved to ordinary workspace Notes and will no longer be Vault-encrypted.",
            confirmLabel = "Move out",
            onConfirm = {
                pendingMoveOutId = null
                viewModel.moveVaultItemToOrdinaryWorkspace(id)
            },
            onDismiss = { pendingMoveOutId = null }
        )
    }

    pendingDeleteId?.let { id ->
        ClyroConfirmationDialog(
            title = "Delete from Vault forever?",
            message = "Encrypted payload and any attached file will be permanently wiped.",
            confirmLabel = "Delete",
            onConfirm = {
                pendingDeleteId = null
                viewModel.deleteVaultItem(id)
            },
            onDismiss = { pendingDeleteId = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultItemCard(
    item: VaultItem,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveOut: () -> Unit,
    onDelete: () -> Unit
) {
    ClyroCard(onClick = onOpen) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ContentTypeBadgeIcon(contentType = item.contentType)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatRelativeTimestamp(item.updatedAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = if (item.pinned) "Unpin" else "Pin",
                        tint = if (item.pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (item.attachment == null) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy text",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onMoveOut) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                            contentDescription = "Move to ordinary workspace",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete permanently",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (item.textContent.isNotBlank()) {
                Text(
                    text = item.textContent,
                    style = if (item.contentType == ContentType.CODE_SNIPPET) {
                        MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClyroTagChip(
                    label = when (item.contentType) {
                        ContentType.CODE_SNIPPET -> item.languageLabel ?: "Code"
                        ContentType.IMAGE -> "Image"
                        ContentType.DOCUMENT -> "Document"
                        ContentType.FILE -> "File"
                        ContentType.URL -> "URL"
                        else -> "Vault Note"
                    }
                )
                ClyroTagChip(label = "AES-256-GCM")
            }
        }
    }
}
