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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.core.ui.formatRelativeTimestamp
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.VaultBackupPreview
import com.vyxorix.vynx.domain.model.VaultItem
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.feature.clipboard.sheetTextFieldColors
import com.vyxorix.vynx.feature.notes.NoteSelectorChip

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VaultEntryEditorSheet(
    existing: VaultItem?,
    onSave: (id: String?, title: String, content: String, type: ContentType, format: NoteFormat, language: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var textContent by remember(existing) { mutableStateOf(existing?.textContent.orEmpty()) }
    var selectedType by remember(existing) {
        mutableStateOf(
            existing?.contentType ?: ContentType.NOTE
        )
    }
    var languageLabel by remember(existing) { mutableStateOf(existing?.languageLabel.orEmpty()) }

    val supportedTypes = remember {
        listOf(
            ContentType.NOTE to "Note",
            ContentType.CODE_SNIPPET to "Snippet",
            ContentType.URL to "URL",
            ContentType.TEXT to "Text"
        )
    }

    val fieldColors = sheetTextFieldColors()
    val fieldShape = RoundedCornerShape(12.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (existing == null) "New encrypted Vault item" else "Edit Vault item",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    supportedTypes.forEach { (type, label) ->
                        NoteSelectorChip(
                            label = label,
                            selected = selectedType == type,
                            onClick = { selectedType = type }
                        )
                    }
                }

                TextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Title") },
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedType == ContentType.CODE_SNIPPET) {
                    TextField(
                        value = languageLabel,
                        onValueChange = { languageLabel = it },
                        placeholder = { Text("Language (optional)") },
                        textStyle = TextStyle(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                TextField(
                    value = textContent,
                    onValueChange = { textContent = it },
                    placeholder = { Text("Encrypted content") },
                    minLines = 5,
                    maxLines = 10,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        fontFamily = if (selectedType == ContentType.CODE_SNIPPET) {
                            FontFamily.Monospace
                        } else {
                            FontFamily.Default
                        },
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            existing?.id,
                            title,
                            textContent,
                            selectedType,
                            if (selectedType == ContentType.CODE_SNIPPET) NoteFormat.CODE else NoteFormat.PLAIN,
                            languageLabel.takeIf { it.isNotBlank() }
                        )
                    },
                    enabled = title.isNotBlank() && textContent.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Save Encrypted")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveFromWorkspaceSheet(
    ordinaryItems: List<WorkspaceEntry>,
    onMoveIntoVault: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Move workspace item to Vault",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Selected item will be encrypted inside the Private Vault and removed from ordinary Notes, Clipboard, and Search.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (ordinaryItems.isEmpty()) {
                    Text(
                        text = "No ordinary workspace items available to move.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ordinaryItems.take(50).forEach { entry ->
                        VynxCard(onClick = { onMoveIntoVault(entry.item.id) }) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = entry.item.title.ifBlank { "Untitled" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = entry.item.textContent.take(80),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Close")
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultBackupPassphraseSheet(
    title: String,
    subtitle: String,
    confirmLabel: String,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var passphrase by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Backup passphrase (min 6 chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val chars = passphrase.toCharArray()
                        passphrase = ""
                        onConfirm(chars)
                    },
                    enabled = passphrase.length >= 6,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(confirmLabel)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultBackupPreviewImportSheet(
    preview: VaultBackupPreview,
    onConfirmImport: (CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var passphrase by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Import Vault Backup", style = MaterialTheme.typography.titleLarge)
            VynxCard {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Format version: v${preview.formatVersion}", style = MaterialTheme.typography.bodyMedium)
                    Text("Exported: ${formatRelativeTimestamp(preview.exportedAt)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Items: ${preview.itemCount} · Attachments: ${preview.attachmentCount}", style = MaterialTheme.typography.titleMedium)
                }
            }
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Re-enter backup passphrase to import") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val chars = passphrase.toCharArray()
                        passphrase = ""
                        onConfirmImport(chars)
                    },
                    enabled = passphrase.length >= 6,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Import")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultAttachmentViewerSheet(
    item: VaultItem,
    decryptedBytes: ByteArray,
    onClose: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val attachment = item.attachment
    val isImage = attachment?.mimeType?.lowercase()?.startsWith("image/") == true
    val isText = !isImage && attachment?.mimeType?.lowercase()?.startsWith("text/") == true
    val bitmap by produceState<Bitmap?>(initialValue = null, item.id, decryptedBytes.size) {
        value = if (isImage) {
            withContext(Dispatchers.Default) {
                decodeDownsampledBitmap(decryptedBytes, maxDimensionPx = 1440)
            }
        } else {
            null
        }
    }
    val textPreview by produceState<String?>(initialValue = null, item.id, decryptedBytes.size) {
        value = if (isText) {
            withContext(Dispatchers.Default) {
                val decoded = decryptedBytes.toString(Charsets.UTF_8)
                if (decoded.length > 32_000) decoded.take(32_000) + "\n… (truncated for preview)" else decoded
            }
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = item.title, style = MaterialTheme.typography.titleLarge)
            if (attachment != null) {
                VynxTagChip(label = "${attachment.mimeType} · ${attachment.sizeBytes} bytes")
            }
            val currentBitmap = bitmap
            val currentTextPreview = textPreview
            if (currentBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        bitmap = currentBitmap.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    )
                }
            } else if (currentTextPreview != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = currentTextPreview,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            } else if (attachment != null) {
                Text(
                    text = "Decrypted in memory (${attachment.sizeBytes} bytes).\nSHA-256 verified: ${attachment.checksumSha256.take(16)}…",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text("Close")
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private fun decodeDownsampledBitmap(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    var sampleSize = 1
    var width = boundsOpts.outWidth
    var height = boundsOpts.outHeight
    while (width > maxDimensionPx || height > maxDimensionPx) {
        sampleSize *= 2
        width /= 2
        height /= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeVaultCredentialSheet(
    onSubmit: (current: CharArray, next: CharArray, confirm: CharArray) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "Change Vault password / PIN", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = current,
                onValueChange = { current = it },
                label = { Text("Current password / PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = next,
                onValueChange = { next = it },
                label = { Text("New password / PIN (min 4 chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = { Text("Confirm new password / PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val c = current.toCharArray()
                        val n = next.toCharArray()
                        val cf = confirm.toCharArray()
                        current = ""
                        next = ""
                        confirm = ""
                        onSubmit(c, n, cf)
                    },
                    enabled = current.isNotEmpty() && next.length >= 4 && confirm.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Update")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
