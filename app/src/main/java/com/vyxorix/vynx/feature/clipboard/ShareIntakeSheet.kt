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

package com.vyxorix.vynx.feature.clipboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.domain.model.SharedIntakePayload
import com.vyxorix.vynx.domain.model.WorkspaceCollection

enum class ShareDestination(val label: String) {
    CLIPBOARD("Clipboard"),
    WORKSPACE_NOTE("Note / Workspace"),
    PRIVATE_VAULT("Private Vault")
}

/**
 * Interactive Share Sheet intake sheet supporting shared text, URLs, and non-video files,
 * allowing explicit user selection of Clipboard, Workspace, or Private Vault.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareIntakeSheet(
    payload: SharedIntakePayload,
    collections: List<WorkspaceCollection>,
    vaultUnlocked: Boolean,
    onSave: (
        destination: ShareDestination,
        title: String,
        text: String,
        collectionId: String?,
        saveAsUrl: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val trimmedText = payload.text?.trim().orEmpty()
    val looksLikeUrl = remember(trimmedText) {
        val lower = trimmedText.lowercase()
        (lower.startsWith("https://") || lower.startsWith("http://")) && !trimmedText.contains(' ')
    }
    val hasFiles = payload.files.isNotEmpty()

    var title by remember { mutableStateOf(payload.title.orEmpty()) }
    var text by remember { mutableStateOf(trimmedText) }
    var destination by remember {
        mutableStateOf(
            when {
                hasFiles -> ShareDestination.WORKSPACE_NOTE
                else -> ShareDestination.CLIPBOARD
            }
        )
    }
    var selectedCollectionId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (hasFiles) "Save Shared Content & Files" else "Save Shared Text",
                style = MaterialTheme.typography.titleLarge
            )

            if (payload.rejectedVideoCount > 0) {
                Text(
                    text = "${payload.rejectedVideoCount} video file(s) skipped — video is out of scope for Vynx v1.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (hasFiles) {
                VynxCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Shared files (${payload.files.size})",
                            style = MaterialTheme.typography.labelLarge
                        )
                        payload.files.forEach { file ->
                            Text(
                                text = "• ${file.fileName} (${file.mimeType})",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (text.isNotBlank() || !hasFiles) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (looksLikeUrl) "Shared URL / Text" else "Shared text") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = "Save to",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareDestination.entries.forEach { option ->
                    val enabled = !(hasFiles && option == ShareDestination.CLIPBOARD && text.isBlank())
                    FilterChip(
                        selected = destination == option,
                        enabled = enabled,
                        onClick = { destination = option },
                        label = { Text(option.label) }
                    )
                }
            }

            if (destination == ShareDestination.WORKSPACE_NOTE && collections.isNotEmpty()) {
                Text(
                    text = "Collection",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCollectionId == null,
                        onClick = { selectedCollectionId = null },
                        label = { Text("Unassigned") }
                    )
                    collections.take(8).forEach { col ->
                        FilterChip(
                            selected = selectedCollectionId == col.id,
                            onClick = { selectedCollectionId = col.id },
                            label = { Text(col.name) }
                        )
                    }
                }
            }

            if (destination == ShareDestination.PRIVATE_VAULT && !vaultUnlocked) {
                Text(
                    text = "Vault is currently locked — you will be prompted to authenticate before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    enabled = text.isNotBlank() || hasFiles,
                    onClick = {
                        onSave(
                            destination,
                            title,
                            text,
                            selectedCollectionId,
                            looksLikeUrl
                        )
                    }
                ) {
                    Text(
                        if (destination == ShareDestination.PRIVATE_VAULT) {
                            "Save to Vault"
                        } else {
                            "Save"
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
