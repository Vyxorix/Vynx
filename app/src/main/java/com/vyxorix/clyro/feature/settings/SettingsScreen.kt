package com.vyxorix.clyro.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.clyro.BuildConfig
import com.vyxorix.clyro.core.common.UiState
import com.vyxorix.clyro.core.ui.ClyroCard
import com.vyxorix.clyro.core.ui.ClyroErrorState
import com.vyxorix.clyro.core.ui.ClyroLoadingState
import com.vyxorix.clyro.core.ui.ClyroSettingsRow
import com.vyxorix.clyro.core.ui.formatFullTimestamp
import com.vyxorix.clyro.domain.model.BackupFormatMode
import com.vyxorix.clyro.domain.model.SortOrder
import com.vyxorix.clyro.domain.model.ThemeMode
import com.vyxorix.clyro.domain.model.UserPreferences
import com.vyxorix.clyro.domain.model.VaultEntryLocation
import com.vyxorix.clyro.domain.model.VaultGestureShortcut
import com.vyxorix.clyro.domain.repository.StorageManagementRepository
import com.vyxorix.clyro.domain.repository.WorkspaceStorageSummary
import com.vyxorix.clyro.feature.backup.BackupOverwriteConfirmationDialog
import com.vyxorix.clyro.feature.backup.BackupUiEvent
import com.vyxorix.clyro.feature.backup.BackupUiState
import com.vyxorix.clyro.feature.backup.BackupViewModel
import com.vyxorix.clyro.feature.backup.DecryptBackupPassphraseSheet
import com.vyxorix.clyro.feature.backup.EncryptedBackupExportSheet
import com.vyxorix.clyro.feature.backup.RestorePreviewSheet
import com.vyxorix.clyro.feature.vault.ChangeVaultCredentialSheet
import com.vyxorix.clyro.platform.backup.SafBackupDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    backupViewModel: BackupViewModel? = null,
    storageManagementRepository: StorageManagementRepository? = null,
    onClearSearchHistory: (() -> Unit)? = null,
    isVaultConfigured: Boolean = false,
    isVaultUnlocked: Boolean = false,
    vaultItemCount: Int = 0,
    biometricSupported: Boolean = false,
    onOpenVault: () -> Unit = {},
    onEnableBiometric: () -> Unit = {},
    onDisableBiometric: () -> Unit = {},
    onChangeCredential: (CharArray, CharArray, CharArray) -> Unit = { _, _, _ -> },
    onRequireVaultSetupMessage: () -> Unit = {},
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit = { _, _, _ -> },
    onRefreshWidgets: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val backupState = backupViewModel?.uiState?.collectAsStateWithLifecycle()?.value ?: BackupUiState()

    var storageSummary by remember { mutableStateOf<WorkspaceStorageSummary?>(null) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showDeleteWorkspaceDialog by remember { mutableStateOf(false) }

    val refreshStorageSummary: () -> Unit = {
        if (storageManagementRepository != null) {
            scope.launch {
                runCatching { storageManagementRepository.getStorageSummary() }
                    .onSuccess { storageSummary = it }
            }
        }
    }

    LaunchedEffect(storageManagementRepository) {
        refreshStorageSummary()
    }

    var showChangeCredentialSheet by remember { mutableStateOf(false) }
    var showEncryptedExportSheet by remember { mutableStateOf(false) }
    var pendingEncryptedPassphrase by remember { mutableStateOf<CharArray?>(null) }
    var pendingIncludeVault by remember { mutableStateOf(false) }
    var pendingOverwriteTarget by remember { mutableStateOf<Pair<Uri, BackupFormatMode>?>(null) }

    LaunchedEffect(backupViewModel) {
        backupViewModel?.events?.collect { event ->
            when (event) {
                is BackupUiEvent.ShowMessage -> onShowSnackbar(event.message, null, null)
                BackupUiEvent.RefreshWidget -> onRefreshWidgets()
            }
        }
    }

    val performWrite: (Uri, BackupFormatMode, CharArray?, Boolean) -> Unit = { uri, mode, pass, incVault ->
        backupViewModel?.exportAndVerify(
            formatMode = mode,
            appVersion = BuildConfig.VERSION_NAME,
            includeVault = incVault,
            passphrase = pass,
            openOutput = { context.contentResolver.openOutputStream(uri, "wt") },
            openInputForVerification = { context.contentResolver.openInputStream(uri) }
        )
    }

    val createEncryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingEncryptedPassphrase
        val incVault = pendingIncludeVault
        pendingEncryptedPassphrase = null
        if (uri != null && pass != null) {
            if (SafBackupDocumentHelper.hasExistingContent(context, uri)) {
                pendingEncryptedPassphrase = pass
                pendingOverwriteTarget = uri to BackupFormatMode.ENCRYPTED_FULL
            } else {
                performWrite(uri, BackupFormatMode.ENCRYPTED_FULL, pass, incVault)
            }
        } else {
            pass?.fill('\u0000')
        }
    }

    val createWorkspaceZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            if (SafBackupDocumentHelper.hasExistingContent(context, uri)) {
                pendingOverwriteTarget = uri to BackupFormatMode.WORKSPACE_ZIP
            } else {
                performWrite(uri, BackupFormatMode.WORKSPACE_ZIP, null, false)
            }
        }
    }

    val openBackupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && backupViewModel != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }
                }.onSuccess { bytes ->
                    if (bytes != null && bytes.isNotEmpty()) {
                        backupViewModel.inspectBackupForRestore(bytes)
                    } else {
                        onShowSnackbar("Selected backup file is empty.", null, null)
                    }
                }.onFailure { err ->
                    onShowSnackbar(
                        "Unable to read backup file: ${err.message ?: "Read error"}",
                        null,
                        null
                    )
                }
            }
        }
    }

    val pickScheduledFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null && backupViewModel != null) {
            backupViewModel.setScheduledBackupDestination(context, treeUri)
        }
    }

    when (val current = state) {
        UiState.Loading -> ClyroLoadingState(label = "Loading settings…", modifier = modifier)
        is UiState.Error -> ClyroErrorState(message = current.message, modifier = modifier)
        is UiState.Ready -> SettingsContent(
            preferences = current.data,
            isVaultConfigured = isVaultConfigured,
            biometricSupported = biometricSupported,
            backupAvailable = backupViewModel != null,
            backupBusy = backupState.isBusy,
            onOpenVault = onOpenVault,
            onOpenChangeCredential = { showChangeCredentialSheet = true },
            onStartEncryptedBackup = { showEncryptedExportSheet = true },
            onStartWorkspaceZipBackup = {
                createWorkspaceZipLauncher.launch("clyro-workspace-backup.zip")
            },
            onStartRestoreBackup = {
                openBackupRestoreLauncher.launch(arrayOf("*/*"))
            },
            onPickScheduledBackupFolder = {
                pickScheduledFolderLauncher.launch(null)
            },
            onToggleScheduledBackup = { enabled ->
                backupViewModel?.updateScheduledBackupEnabled(context, enabled)
            },
            onScheduledFrequencyChanged = { hours ->
                backupViewModel?.updateScheduledFrequency(context, hours)
            },
            onScheduledBatteryConstraintChanged = { required ->
                backupViewModel?.updateScheduledBatteryConstraint(context, required)
            },
            onRunScheduledBackupNow = {
                backupViewModel?.runScheduledBackupNow(context)
            },
            onThemeSelected = viewModel::updateThemeMode,
            onSortOrderSelected = viewModel::updateDefaultSortOrder,
            onRetentionSelected = viewModel::updateClipboardRetentionDays,
            onCompactViewChanged = viewModel::updateCompactView,
            onShowPinnedChanged = viewModel::updateShowPinnedSection,
            onShowRecentChanged = viewModel::updateShowRecentSection,
            onSearchHistoryChanged = viewModel::updateSearchHistoryEnabled,
            onAppLockChanged = { enabled ->
                if (enabled && !isVaultConfigured) {
                    onRequireVaultSetupMessage()
                    onOpenVault()
                } else {
                    viewModel.updateAppLockEnabled(enabled)
                }
            },
            onBiometricChanged = { enabled ->
                if (!isVaultConfigured) {
                    onRequireVaultSetupMessage()
                    onOpenVault()
                } else if (enabled) {
                    onEnableBiometric()
                } else {
                    onDisableBiometric()
                    viewModel.updateBiometricUnlockEnabled(false)
                }
            },
            onVaultEntryLocationSelected = viewModel::updateVaultEntryLocation,
            onVaultGestureShortcutSelected = viewModel::updateVaultGestureShortcut,
            onAutoLockBackgroundChanged = viewModel::updateAutoLockOnBackground,
            onInactivityTimeoutSelected = viewModel::updateInactivityTimeoutSeconds,
            onSecureScreenChanged = viewModel::updateSecureScreenInVault,
            storageSummary = storageSummary,
            storageManagementAvailable = storageManagementRepository != null,
            onEmptyTrash = {
                scope.launch {
                    val removed = storageManagementRepository?.emptyWorkspaceTrash() ?: 0
                    refreshStorageSummary()
                    onShowSnackbar("Permanently removed $removed trashed item(s)", null, null)
                }
            },
            onClearSearchHistory = onClearSearchHistory,
            onRequestDeleteWorkspace = { showDeleteWorkspaceDialog = true },
            onOpenLicenses = { showLicensesDialog = true },
            modifier = modifier
        )
    }

    if (showDeleteWorkspaceDialog) {
        DeleteWorkspaceConfirmationDialog(
            onConfirmDelete = {
                showDeleteWorkspaceDialog = false
                scope.launch {
                    storageManagementRepository?.deleteAllOrdinaryWorkspaceData()
                    refreshStorageSummary()
                    onShowSnackbar(
                        "Ordinary workspace data cleared (Private Vault preserved)",
                        null,
                        null
                    )
                }
            },
            onDismiss = { showDeleteWorkspaceDialog = false }
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }

    if (showChangeCredentialSheet) {
        ChangeVaultCredentialSheet(
            onSubmit = { current, next, confirm ->
                showChangeCredentialSheet = false
                onChangeCredential(current, next, confirm)
            },
            onDismiss = { showChangeCredentialSheet = false }
        )
    }

    if (showEncryptedExportSheet) {
        EncryptedBackupExportSheet(
            vaultUnlocked = isVaultUnlocked,
            vaultItemCount = vaultItemCount,
            onConfirm = { passphrase, includeVault ->
                showEncryptedExportSheet = false
                pendingEncryptedPassphrase?.fill('\u0000')
                pendingEncryptedPassphrase = passphrase
                pendingIncludeVault = includeVault
                createEncryptedBackupLauncher.launch("clyro-backup.clyrobak")
            },
            onDismiss = { showEncryptedExportSheet = false }
        )
    }

    val overwriteTarget = pendingOverwriteTarget
    if (overwriteTarget != null) {
        BackupOverwriteConfirmationDialog(
            formatMode = overwriteTarget.second,
            onConfirmOverwrite = {
                val (uri, mode) = overwriteTarget
                pendingOverwriteTarget = null
                val pass = pendingEncryptedPassphrase
                val incVault = pendingIncludeVault
                pendingEncryptedPassphrase = null
                performWrite(uri, mode, pass, incVault)
            },
            onDismiss = {
                pendingOverwriteTarget = null
                pendingEncryptedPassphrase?.fill('\u0000')
                pendingEncryptedPassphrase = null
            }
        )
    }

    if (backupState.needsPassphraseForRestore && backupViewModel != null) {
        DecryptBackupPassphraseSheet(
            errorText = backupState.restorePassphraseError,
            isBusy = backupState.isBusy,
            onSubmit = backupViewModel::submitRestorePassphrase,
            onDismiss = backupViewModel::dismissRestore
        )
    }

    val preview = backupState.pendingPreview
    if (preview != null && backupViewModel != null) {
        RestorePreviewSheet(
            preview = preview,
            isBusy = backupState.isBusy,
            onConfirmRestore = backupViewModel::confirmRestore,
            onDismiss = backupViewModel::dismissRestore
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsContent(
    preferences: UserPreferences,
    isVaultConfigured: Boolean,
    biometricSupported: Boolean,
    backupAvailable: Boolean,
    backupBusy: Boolean,
    onOpenVault: () -> Unit,
    onOpenChangeCredential: () -> Unit,
    onStartEncryptedBackup: () -> Unit,
    onStartWorkspaceZipBackup: () -> Unit,
    onStartRestoreBackup: () -> Unit,
    onPickScheduledBackupFolder: () -> Unit,
    onToggleScheduledBackup: (Boolean) -> Unit,
    onScheduledFrequencyChanged: (Int) -> Unit,
    onScheduledBatteryConstraintChanged: (Boolean) -> Unit,
    onRunScheduledBackupNow: () -> Unit,
    onThemeSelected: (ThemeMode) -> Unit,
    onSortOrderSelected: (SortOrder) -> Unit,
    onRetentionSelected: (Int) -> Unit,
    onCompactViewChanged: (Boolean) -> Unit,
    onShowPinnedChanged: (Boolean) -> Unit,
    onShowRecentChanged: (Boolean) -> Unit,
    onSearchHistoryChanged: (Boolean) -> Unit,
    onAppLockChanged: (Boolean) -> Unit,
    onBiometricChanged: (Boolean) -> Unit,
    onVaultEntryLocationSelected: (VaultEntryLocation) -> Unit,
    onVaultGestureShortcutSelected: (VaultGestureShortcut) -> Unit,
    onAutoLockBackgroundChanged: (Boolean) -> Unit,
    onInactivityTimeoutSelected: (Int) -> Unit,
    onSecureScreenChanged: (Boolean) -> Unit,
    storageSummary: WorkspaceStorageSummary?,
    storageManagementAvailable: Boolean,
    onEmptyTrash: () -> Unit,
    onClearSearchHistory: (() -> Unit)?,
    onRequestDeleteWorkspace: () -> Unit,
    onOpenLicenses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val retentionOptions = listOf(
        7 to "7 days",
        30 to "30 days",
        90 to "90 days",
        UserPreferences.RETENTION_FOREVER_DAYS to "Keep forever"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsSectionLabel(title = "Appearance")
        }

        item {
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Choose light, dark, or follow system appearance.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeSelected(mode) },
                                label = {
                                    Text(
                                        text = when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            ClyroSettingsRow(
                title = "Compact cards",
                subtitle = "Show condensed item cards on dashboard and lists",
                icon = Icons.Outlined.Palette,
                onClick = { onCompactViewChanged(!preferences.compactViewEnabled) },
                trailingContent = {
                    Switch(
                        checked = preferences.compactViewEnabled,
                        onCheckedChange = onCompactViewChanged
                    )
                }
            )
        }

        item {
            SettingsSectionLabel(title = "Dashboard & Sorting")
        }

        item {
            ClyroSettingsRow(
                title = "Show pinned section",
                subtitle = "Display pinned workspace items on Home",
                icon = Icons.Outlined.Dashboard,
                onClick = { onShowPinnedChanged(!preferences.showPinnedSectionOnHome) },
                trailingContent = {
                    Switch(
                        checked = preferences.showPinnedSectionOnHome,
                        onCheckedChange = onShowPinnedChanged
                    )
                }
            )
        }

        item {
            ClyroSettingsRow(
                title = "Show recent section",
                subtitle = "Display recently accessed items on Home",
                icon = Icons.Outlined.Dashboard,
                onClick = { onShowRecentChanged(!preferences.showRecentSectionOnHome) },
                trailingContent = {
                    Switch(
                        checked = preferences.showRecentSectionOnHome,
                        onCheckedChange = onShowRecentChanged
                    )
                }
            )
        }

        item {
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Default sort order",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SortOrder.entries.forEach { order ->
                            FilterChip(
                                selected = preferences.defaultSortOrder == order,
                                onClick = { onSortOrderSelected(order) },
                                label = { Text(text = order.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel(title = "Clipboard & Search")
        }

        item {
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Clipboard retention",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Configured retention window for upcoming clipboard history.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        retentionOptions.forEach { (days, label) ->
                            FilterChip(
                                selected = preferences.clipboardRetentionDays == days,
                                onClick = { onRetentionSelected(days) },
                                label = { Text(text = label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            ClyroSettingsRow(
                title = "Save search history",
                subtitle = "Keep recent local queries for quick access",
                icon = Icons.Outlined.History,
                onClick = { onSearchHistoryChanged(!preferences.searchHistoryEnabled) },
                trailingContent = {
                    Switch(
                        checked = preferences.searchHistoryEnabled,
                        onCheckedChange = onSearchHistoryChanged
                    )
                }
            )
        }

        if (backupAvailable) {
            item {
                SettingsSectionLabel(title = "Backup & Restore")
            }

            item {
                ClyroSettingsRow(
                    title = "Export Encrypted Backup (.clyrobak)",
                    subtitle = if (backupBusy) {
                        "Writing & verifying checksums…"
                    } else {
                        "AES-256-GCM authenticated archive with workspace, attachments & optional Vault"
                    },
                    icon = Icons.Outlined.Backup,
                    onClick = { if (!backupBusy) onStartEncryptedBackup() }
                )
            }

            item {
                ClyroSettingsRow(
                    title = "Export Workspace ZIP (.zip)",
                    subtitle = "Portable JSON + attachments archive (Private Vault strictly excluded)",
                    icon = Icons.Outlined.FolderOpen,
                    onClick = { if (!backupBusy) onStartWorkspaceZipBackup() }
                )
            }

            item {
                ClyroSettingsRow(
                    title = "Restore from Backup",
                    subtitle = "Verify SHA-256 checksums, preview conflicts, and restore safely",
                    icon = Icons.Outlined.Restore,
                    onClick = { if (!backupBusy) onStartRestoreBackup() }
                )
            }

            item {
                ClyroCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Scheduled Local Backups (WorkManager)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Periodically exports verified workspace ZIPs to your chosen folder. Vault items are excluded from unattended scheduled backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        ClyroSettingsRow(
                            title = "Enable scheduled backups",
                            subtitle = preferences.scheduledBackupTreeLabel
                                ?: "Choose a backup folder first",
                            icon = Icons.Outlined.Schedule,
                            onClick = { onToggleScheduledBackup(!preferences.scheduledBackupEnabled) },
                            trailingContent = {
                                Switch(
                                    checked = preferences.scheduledBackupEnabled,
                                    onCheckedChange = onToggleScheduledBackup
                                )
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPickScheduledBackupFolder,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (preferences.scheduledBackupTreeUri == null) {
                                        "Choose Folder"
                                    } else {
                                        "Change Folder"
                                    }
                                )
                            }
                            Button(
                                onClick = onRunScheduledBackupNow,
                                enabled = preferences.scheduledBackupTreeUri != null && !backupBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Run Now")
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(24 to "Daily", 168 to "Weekly").forEach { (hours, label) ->
                                FilterChip(
                                    selected = preferences.scheduledBackupFrequencyHours == hours,
                                    onClick = { onScheduledFrequencyChanged(hours) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        ClyroSettingsRow(
                            title = "Require battery not low",
                            subtitle = "Respect Android power restrictions during background runs",
                            icon = Icons.Outlined.Timer,
                            onClick = {
                                onScheduledBatteryConstraintChanged(!preferences.scheduledBackupRequireBatteryNotLow)
                            },
                            trailingContent = {
                                Switch(
                                    checked = preferences.scheduledBackupRequireBatteryNotLow,
                                    onCheckedChange = onScheduledBatteryConstraintChanged
                                )
                            }
                        )

                        if (preferences.lastBackupStatus.isNotBlank()) {
                            val timeText = if (preferences.lastBackupTimestampMillis > 0L) {
                                formatFullTimestamp(preferences.lastBackupTimestampMillis)
                            } else {
                                ""
                            }
                            Text(
                                text = listOf(preferences.lastBackupStatus, timeText)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (preferences.lastBackupSucceeded) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel(title = "Security & Private Vault")
        }

        item {
            ClyroSettingsRow(
                title = "Open Private Vault",
                subtitle = if (isVaultConfigured) {
                    "AES-256-GCM encrypted notes, snippets, and files"
                } else {
                    "Set up your password/PIN to initialize Vault"
                },
                icon = Icons.Outlined.Lock,
                onClick = onOpenVault
            )
        }

        if (isVaultConfigured) {
            item {
                ClyroSettingsRow(
                    title = "Change Vault password / PIN",
                    subtitle = "Re-wrap Vault encryption key without re-encrypting files",
                    icon = Icons.Outlined.Key,
                    onClick = onOpenChangeCredential
                )
            }
        }

        item {
            ClyroSettingsRow(
                title = "App Lock",
                subtitle = "Require authentication whenever CLYRO opens or returns from background",
                icon = Icons.Outlined.Security,
                onClick = { onAppLockChanged(!preferences.appLockEnabled) },
                trailingContent = {
                    Switch(
                        checked = preferences.appLockEnabled,
                        onCheckedChange = onAppLockChanged
                    )
                }
            )
        }

        if (biometricSupported) {
            item {
                ClyroSettingsRow(
                    title = "Biometric unlock",
                    subtitle = "Use Android Keystore biometric key wrapping alongside your password",
                    icon = Icons.Outlined.Fingerprint,
                    onClick = { onBiometricChanged(!preferences.biometricUnlockEnabled) },
                    trailingContent = {
                        Switch(
                            checked = preferences.biometricUnlockEnabled,
                            onCheckedChange = onBiometricChanged
                        )
                    }
                )
            }
        }

        item {
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Discreet Vault entry button",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VaultEntryLocation.entries.forEach { location ->
                            FilterChip(
                                selected = preferences.vaultEntryLocation == location,
                                onClick = { onVaultEntryLocationSelected(location) },
                                label = { Text(location.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Vault gesture shortcut",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Convenience shortcut opening the authentication gate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VaultGestureShortcut.entries.forEach { shortcut ->
                            FilterChip(
                                selected = preferences.vaultGestureShortcut == shortcut,
                                onClick = { onVaultGestureShortcutSelected(shortcut) },
                                label = { Text(shortcut.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            ClyroSettingsRow(
                title = "Auto-lock on background",
                subtitle = "Lock Vault and wipe active session key when leaving app",
                icon = Icons.Outlined.Timer,
                onClick = { onAutoLockBackgroundChanged(!preferences.autoLockOnBackground) },
                trailingContent = {
                    Switch(
                        checked = preferences.autoLockOnBackground,
                        onCheckedChange = onAutoLockBackgroundChanged
                    )
                }
            )
        }

        item {
            val timeoutOptions = listOf(
                30 to "30s",
                60 to "1 min",
                300 to "5 min",
                900 to "15 min",
                0 to "Off"
            )
            ClyroCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Inactivity lock timeout",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        timeoutOptions.forEach { (seconds, label) ->
                            FilterChip(
                                selected = preferences.inactivityLockTimeoutSeconds == seconds,
                                onClick = { onInactivityTimeoutSelected(seconds) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            ClyroSettingsRow(
                title = "Block screenshots in Vault",
                subtitle = "Apply FLAG_SECURE to hide Vault screens from Recents and captures",
                icon = Icons.Outlined.ScreenshotMonitor,
                onClick = { onSecureScreenChanged(!preferences.secureScreenInVault) },
                trailingContent = {
                    Switch(
                        checked = preferences.secureScreenInVault,
                        onCheckedChange = onSecureScreenChanged
                    )
                }
            )
        }

        if (storageManagementAvailable || onClearSearchHistory != null) {
            item {
                SettingsSectionLabel(title = "Storage & Data Management")
            }

            if (storageSummary != null) {
                item {
                    ClyroSettingsRow(
                        title = "Local storage usage",
                        subtitle = buildString {
                            append("${storageSummary.activeItemsCount} active items · ")
                            append("${storageSummary.trashedItemsCount} in Trash · ")
                            append("${storageSummary.attachmentCount} attachments (${formatStorageBytes(storageSummary.workspaceAttachmentBytes)})")
                            if (storageSummary.vaultItemCount > 0) {
                                append(" · Vault: ${storageSummary.vaultItemCount} items (${formatStorageBytes(storageSummary.vaultBlobBytes)})")
                            }
                        },
                        icon = Icons.Outlined.Storage
                    )
                }

                item {
                    ClyroSettingsRow(
                        title = "Empty Workspace Trash",
                        subtitle = if (storageSummary.trashedItemsCount > 0) {
                            "Permanently delete ${storageSummary.trashedItemsCount} trashed item(s) and their attachments"
                        } else {
                            "Workspace Trash is currently empty"
                        },
                        icon = Icons.Outlined.DeleteSweep,
                        onClick = { if (storageSummary.trashedItemsCount > 0) onEmptyTrash() }
                    )
                }
            }

            if (onClearSearchHistory != null) {
                item {
                    ClyroSettingsRow(
                        title = "Clear Search History",
                        subtitle = "Remove all recent local search queries",
                        icon = Icons.Outlined.History,
                        onClick = onClearSearchHistory
                    )
                }
            }

            if (storageManagementAvailable) {
                item {
                    ClyroSettingsRow(
                        title = "Delete ordinary workspace data",
                        subtitle = "Clear clipboard, notes, collections, tags, templates & attachments (Private Vault preserved)",
                        icon = Icons.Outlined.DeleteSweep,
                        onClick = onRequestDeleteWorkspace
                    )
                }
            }
        }

        item {
            SettingsSectionLabel(title = "Privacy & About")
        }

        item {
            ClyroSettingsRow(
                title = "Offline-first & recovery notice",
                subtitle = "Zero network permissions or cloud accounts. If you forget your password/PIN without an encrypted backup, Vault data cannot be recovered.",
                icon = Icons.Outlined.Security
            )
        }

        item {
            ClyroSettingsRow(
                title = "Open-source licenses",
                subtitle = "GNU GPL-3.0 · View third-party library attributions",
                icon = Icons.Outlined.Description,
                onClick = onOpenLicenses
            )
        }

        item {
            ClyroSettingsRow(
                title = "CLYRO v${BuildConfig.VERSION_NAME}",
                subtitle = "Package ${BuildConfig.APPLICATION_ID} · GNU GPL-3.0",
                icon = Icons.Outlined.Info
            )
        }
    }
}

@Composable
private fun DeleteWorkspaceConfirmationDialog(
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmationText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ordinary workspace data?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This permanently deletes all ordinary clipboard entries, notes, collections, tags, templates, workflows, search history, and ordinary attachments. Private Vault contents remain preserved.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = confirmationText,
                    onValueChange = { confirmationText = it },
                    label = { Text("Type DELETE to confirm") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = confirmationText.trim() == "DELETE",
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                onClick = onConfirmDelete
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun OpenSourceLicensesDialog(
    onDismiss: () -> Unit
) {
    val licenses = listOf(
        "CLYRO (Vyxorix)" to "GNU General Public License v3.0 (GPL-3.0)",
        "Kotlin & Kotlin Coroutines & Kotlin Serialization" to "Apache License 2.0",
        "Jetpack Compose BOM & Material 3" to "Apache License 2.0",
        "AndroidX Core, Activity, Lifecycle, Navigation" to "Apache License 2.0",
        "AndroidX Room, DataStore, Biometric, WorkManager" to "Apache License 2.0",
        "Test dependencies (JUnit4 · Robolectric · AndroidX Test)" to "Eclipse Public License 1.0 / MIT / Apache 2.0"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open-Source Licenses") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CLYRO includes zero analytics, ad, or closed-source proprietary SDKs. All third-party runtime libraries are GPL-3.0 compatible:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                licenses.forEach { (component, license) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = component, style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = license,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun formatStorageBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun SettingsSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp)
    )
}
