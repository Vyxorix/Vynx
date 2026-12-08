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

package com.vyxorix.vynx.feature.collections

import com.vyxorix.vynx.core.ui.VynxIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.collectionIconForName
import com.vyxorix.vynx.domain.model.CollectionDeleteStrategy
import com.vyxorix.vynx.domain.model.CollectionPalette
import com.vyxorix.vynx.domain.model.CollectionSummary
import com.vyxorix.vynx.domain.model.TagSummary
import com.vyxorix.vynx.domain.model.WorkspaceCollection

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CollectionEditorSheet(
    existing: WorkspaceCollection?,
    defaultParentId: String?,
    availableParents: List<WorkspaceCollection>,
    onSave: (
        id: String?,
        name: String,
        description: String,
        parentId: String?,
        colorHex: Long?,
        iconName: String?,
        pinned: Boolean,
        favorite: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var parentId by remember(existing, defaultParentId) {
        mutableStateOf(existing?.parentId ?: defaultParentId)
    }
    var selectedColor by remember(existing) { mutableStateOf(existing?.colorHex) }
    var selectedIcon by remember(existing) { mutableStateOf(existing?.iconName ?: "folder") }
    var pinned by remember(existing) { mutableStateOf(existing?.pinned ?: false) }
    var favorite by remember(existing) { mutableStateOf(existing?.favorite ?: false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "New folder / collection" else "Edit folder",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(text = "Parent folder", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = parentId == null,
                    onClick = { parentId = null },
                    label = { Text("Root") }
                )
                availableParents
                    .filter { it.id != existing?.id }
                    .forEach { parent ->
                        FilterChip(
                            selected = parentId == parent.id,
                            onClick = { parentId = parent.id },
                            label = { Text(parent.name) }
                        )
                    }
            }

            Text(text = "Color", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CollectionPalette.colors.forEach { (label, hex) ->
                    val isSelected = selectedColor == hex
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { selectedColor = if (isSelected) null else hex },
                        shape = CircleShape,
                        color = Color(hex),
                        border = if (isSelected) {
                            BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface)
                        } else {
                            null
                        }
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = label,
                                    tint = Color.Black,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Text(text = "Icon", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CollectionPalette.icons.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedIcon == key,
                        onClick = { selectedIcon = key },
                        leadingIcon = {
                            Icon(
                                imageVector = collectionIconForName(key),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { pinned = !pinned }
                ) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text("Pin folder")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { favorite = !favorite }
                ) {
                    Checkbox(checked = favorite, onCheckedChange = { favorite = it })
                    Text("Favorite")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            existing?.id,
                            name,
                            description,
                            parentId,
                            selectedColor,
                            selectedIcon,
                            pinned,
                            favorite
                        )
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                ) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SafeDeleteCollectionDialog(
    summary: CollectionSummary,
    otherCollections: List<WorkspaceCollection>,
    onConfirmDelete: (CollectionDeleteStrategy) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(0) }
    var targetCollectionId by remember(otherCollections) {
        mutableStateOf(otherCollections.firstOrNull()?.id)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"${summary.collection.name}\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Contains ${summary.activeItemCount} item(s) and ${summary.childCollectionCount} sub-folder(s). Sub-folders will move up one level. Choose what to do with contained items:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMode = 0 }
                ) {
                    RadioButton(selected = selectedMode == 0, onClick = { selectedMode = 0 })
                    Text("Move items to Unassigned", style = MaterialTheme.typography.bodyMedium)
                }
                if (otherCollections.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMode = 1 }
                    ) {
                        RadioButton(selected = selectedMode == 1, onClick = { selectedMode = 1 })
                        Text(
                            text = "Move items to: ${otherCollections.firstOrNull { it.id == targetCollectionId }?.name ?: ""}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (selectedMode == 1 && otherCollections.size > 1) {
                        otherCollections.forEach { candidate ->
                            TextButton(onClick = { targetCollectionId = candidate.id }) {
                                Text(
                                    text = if (candidate.id == targetCollectionId) "✓ ${candidate.name}" else candidate.name
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMode = 2 }
                ) {
                    RadioButton(selected = selectedMode == 2, onClick = { selectedMode = 2 })
                    Text("Move items to Trash", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val strategy = when (selectedMode) {
                        1 -> targetCollectionId?.let { CollectionDeleteStrategy.MoveItemsToCollection(it) }
                            ?: CollectionDeleteStrategy.MoveItemsToUnassigned
                        2 -> CollectionDeleteStrategy.MoveItemsToTrash
                        else -> CollectionDeleteStrategy.MoveItemsToUnassigned
                    }
                    onConfirmDelete(strategy)
                }
            ) {
                Text("Delete folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManagerSheet(
    tags: List<TagSummary>,
    onCreateTag: (String) -> Unit,
    onRenameTag: (id: String, newName: String) -> Unit,
    onDeleteTag: (id: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newTagName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<TagSummary?>(null) }
    var renameValue by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "Manage tags", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newTagName,
                    onValueChange = { newTagName = it },
                    label = { Text("New tag name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onCreateTag(newTagName)
                        newTagName = ""
                    },
                    enabled = newTagName.isNotBlank(),
                    modifier = Modifier.sizeIn(minHeight = 48.dp)
                ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = "Add tag")
                }
            }

            if (tags.isEmpty()) {
                Text(
                    text = "No tags yet. Create one above or add comma-separated tags inside any note or clip.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                tags.forEach { summary ->
                    VynxCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${summary.tag.name}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${summary.itemCount} active item(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    renameTarget = summary
                                    renameValue = summary.tag.name
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Rename tag"
                                )
                            }
                            IconButton(onClick = { onDeleteTag(summary.tag.id) }) {
                                Icon(
                                    imageVector = VynxIcons.DeleteOutline,
                                    contentDescription = "Delete tag",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val target = renameTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename #${target.tag.name}") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text("New tag name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameTag(target.tag.id, renameValue)
                        renameTarget = null
                    },
                    enabled = renameValue.isNotBlank()
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkMoveCollectionDialog(
    selectedCount: Int,
    collections: List<WorkspaceCollection>,
    onMoveTo: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move $selectedCount item(s)") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { onMoveTo(null) },
                    label = { Text("Unassigned") }
                )
                collections.forEach { collection ->
                    FilterChip(
                        selected = false,
                        onClick = { onMoveTo(collection.id) },
                        label = { Text(collection.name) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BulkAddTagsDialog(
    selectedCount: Int,
    onApplyTags: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tag $selectedCount item(s)") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Tags (comma-separated)") },
                placeholder = { Text("e.g. important, review") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = input.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    onApplyTags(parsed)
                },
                enabled = input.isNotBlank()
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
