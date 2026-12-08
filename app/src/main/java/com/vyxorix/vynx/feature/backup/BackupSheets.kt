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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.backup.BackupArchiveEngine
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.formatFullTimestamp
import com.vyxorix.vynx.domain.model.BackupFormatMode
import com.vyxorix.vynx.domain.model.BackupPreview
import com.vyxorix.vynx.domain.model.RestoreConflictStrategy

/**
 * Sheet shown before creating an encrypted backup so user sets a strong passphrase and Vault inclusion choice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncryptedBackupExportSheet(
    vaultUnlocked: Boolean,
    vaultItemCount: Int,
    onConfirm: (passphrase: CharArray, includeVault: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var includeVault by remember { mutableStateOf(vaultUnlocked) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Create Encrypted Backup",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Uses AES-256-GCM authenticated encryption + SHA-256 checksums across all metadata and attachments.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    error = null
                },
                label = { Text("Backup passphrase (min ${BackupArchiveEngine.MIN_PASSPHRASE_LENGTH} chars)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = confirmPassphrase,
                onValueChange = {
                    confirmPassphrase = it
                    error = null
                },
                label = { Text("Confirm passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            VynxCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include Private Vault items",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = when {
                                vaultUnlocked -> "$vaultItemCount unlocked Vault items will be included encrypted."
                                vaultItemCount > 0 -> "Vault is locked. Unlock Private Vault first if you want Vault items included; otherwise Vault remains excluded & safe on device."
                                else -> "No Private Vault items stored."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeVault && vaultUnlocked,
                        onCheckedChange = { includeVault = it },
                        enabled = vaultUnlocked
                    )
                }
            }

            error?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            passphrase.length < BackupArchiveEngine.MIN_PASSPHRASE_LENGTH ->
                                error = "Use at least ${BackupArchiveEngine.MIN_PASSPHRASE_LENGTH} characters."
                            passphrase != confirmPassphrase ->
                                error = "Passphrases do not match."
                            else -> onConfirm(passphrase.toCharArray(), includeVault && vaultUnlocked)
                        }
                    }
                ) {
                    Text("Choose Save Location")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Passphrase prompt shown when inspecting an encrypted `.vynxbak` file for restore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecryptBackupPassphraseSheet(
    errorText: String?,
    isBusy: Boolean,
    onSubmit: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Unlock Encrypted Backup",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Enter the backup passphrase to verify manifest checksums and preview restore contents.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Backup passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Button(
                    enabled = passphrase.isNotEmpty() && !isBusy,
                    onClick = { onSubmit(passphrase.toCharArray()) }
                ) {
                    Text(if (isBusy) "Verifying…" else "Verify & Preview")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Non-mutating restore preview + duplicate/conflict resolution selector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestorePreviewSheet(
    preview: BackupPreview,
    isBusy: Boolean,
    onConfirmRestore: (RestoreConflictStrategy, applyPreferences: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var strategy by remember { mutableStateOf(RestoreConflictStrategy.SKIP_EXISTING) }
    var applyPreferences by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Restore Preview (Integrity Verified)",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Created ${formatFullTimestamp(preview.createdAt)} · App v${preview.appVersion} · Format v${preview.formatVersion}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            VynxCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "SHA-256 Checksums Verified (${preview.verifiedEntryCount} entries)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Workspace items: ${preview.totalItems} (${preview.conflictingItems} conflicting)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Collections: ${preview.totalCollections} (${preview.conflictingCollections} conflicting) · Tags: ${preview.totalTags}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Attachments: ${preview.totalAttachments} · Templates: ${preview.totalTemplates} · Workflows: ${preview.totalWorkflows}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (preview.includesVault) {
                        Text(
                            text = if (preview.canRestoreVault) {
                                "Private Vault: ${preview.totalVaultItems} items ready to restore into unlocked Vault"
                            } else {
                                "Private Vault: ${preview.totalVaultItems} items included (unlock Vault first to import Vault items)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (preview.canRestoreVault) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    } else {
                        Text(
                            text = preview.vaultStatusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = "Conflict handling",
                style = MaterialTheme.typography.titleSmall
            )
            RestoreConflictStrategy.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = strategy == option,
                            onClick = { strategy = option }
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = strategy == option,
                        onClick = { strategy = option }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = option.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = applyPreferences,
                    onCheckedChange = { applyPreferences = it }
                )
                Text(
                    text = "Also restore appearance, sort, and home display preferences",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onDismiss, enabled = !isBusy) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    enabled = !isBusy,
                    onClick = { onConfirmRestore(strategy, applyPreferences) }
                ) {
                    Text(if (isBusy) "Restoring…" else "Restore Now")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * Confirmation dialog preventing accidental overwrite of an existing non-empty backup file.
 */
@Composable
fun BackupOverwriteConfirmationDialog(
    formatMode: BackupFormatMode,
    onConfirmOverwrite: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Overwrite existing backup?") },
        text = {
            Text(
                "The selected ${formatMode.extension} destination already contains an existing backup file. Confirm if you want to overwrite it."
            )
        },
        confirmButton = {
            Button(onClick = onConfirmOverwrite) {
                Text("Overwrite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
