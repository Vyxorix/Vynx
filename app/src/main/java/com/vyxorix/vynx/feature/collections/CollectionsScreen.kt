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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxCollectionCard
import com.vyxorix.vynx.core.ui.VynxConfirmationDialog
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxErrorState
import com.vyxorix.vynx.core.ui.VynxLinkedText
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.core.ui.ContentTypeBadgeIcon
import com.vyxorix.vynx.core.ui.formatRelativeTimestamp
import com.vyxorix.vynx.domain.model.CollectionSummary
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.OrganizationFilter
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun CollectionsScreen(
    viewModel: CollectionsViewModel,
    onCreateNote: (collectionId: String?) -> Unit,
    onCreateSnippet: (collectionId: String?) -> Unit,
    onOpenItem: (WorkspaceEntry) -> Unit,
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showFolderEditor by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<WorkspaceCollection?>(null) }
    var deletingFolderSummary by remember { mutableStateOf<CollectionSummary?>(null) }
    var showTagManager by remember { mutableStateOf(false) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var pendingPermanentDeleteId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CollectionsUiEvent.ShowMessage -> {
                    val undoIds = event.undoTrashIds
                    onShowSnackbar(
                        event.message,
                        if (undoIds.isNotEmpty()) "Undo" else null,
                        if (undoIds.isNotEmpty()) {
                            { viewModel.restoreItems(undoIds) }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    when {
        state.isLoading -> VynxLoadingState(label = "Loading workspace…", modifier = modifier)
        state.errorMessage != null -> VynxErrorState(message = state.errorMessage.orEmpty(), modifier = modifier)
        else -> CollectionsContent(
            state = state,
            onCreateNote = { onCreateNote(state.currentCollectionId) },
            onCreateSnippet = { onCreateSnippet(state.currentCollectionId) },
            onNewFolder = {
                editingFolder = null
                showFolderEditor = true
            },
            onOpenTagManager = { showTagManager = true },
            onNavigateUp = viewModel::navigateUp,
            onOpenCollection = { viewModel.openCollection(it) },
            onEditCollection = {
                editingFolder = it
                showFolderEditor = true
            },
            onDeleteCollection = { deletingFolderSummary = it },
            onReorderCollection = viewModel::reorderCollection,
            onSelectFilter = viewModel::selectFilter,
            onSelectTag = viewModel::selectTagFilter,
            onCycleSort = viewModel::cycleSortOrder,
            onEntryClick = { entry ->
                if (state.selectedItemIds.isNotEmpty()) {
                    viewModel.toggleSelection(entry.item.id)
                } else {
                    onOpenItem(entry)
                }
            },
            onEntryLongClick = { viewModel.toggleSelection(it.item.id) },
            onCopyEntry = { entry ->
                if (AndroidClipboardHelper.copyText(context, entry.item.title, entry.item.textContent)) {
                    viewModel.notifyMessage("Copied to clipboard")
                }
            },
            onRestoreFromTrash = { viewModel.restoreItems(listOf(it)) },
            onRequestPermanentDelete = { pendingPermanentDeleteId = it },
            onClearSelection = viewModel::clearSelection,
            onBulkMove = { showBulkMoveDialog = true },
            onBulkTag = { showBulkTagDialog = true },
            onBulkArchive = {
                val unarchive = state.selectedFilter == OrganizationFilter.ARCHIVED
                viewModel.bulkArchive(!unarchive)
            },
            onBulkTrash = viewModel::bulkMoveToTrash,
            modifier = modifier
        )
    }

    if (showFolderEditor) {
        CollectionEditorSheet(
            existing = editingFolder,
            defaultParentId = state.currentCollectionId,
            availableParents = state.allCollections.map { it.collection },
            onSave = { id, name, desc, parentId, colorHex, iconName, pinned, favorite ->
                viewModel.saveCollection(id, name, desc, parentId, colorHex, iconName, pinned, favorite)
                showFolderEditor = false
            },
            onDismiss = { showFolderEditor = false }
        )
    }

    val deleteTarget = deletingFolderSummary
    if (deleteTarget != null) {
        SafeDeleteCollectionDialog(
            summary = deleteTarget,
            otherCollections = state.allCollections
                .map { it.collection }
                .filter { it.id != deleteTarget.collection.id },
            onConfirmDelete = { strategy ->
                viewModel.deleteCollection(deleteTarget.collection.id, strategy)
                deletingFolderSummary = null
            },
            onDismiss = { deletingFolderSummary = null }
        )
    }

    if (showTagManager) {
        TagManagerSheet(
            tags = state.tags,
            onCreateTag = viewModel::createTag,
            onRenameTag = viewModel::renameTag,
            onDeleteTag = viewModel::deleteTag,
            onDismiss = { showTagManager = false }
        )
    }

    if (showBulkMoveDialog) {
        BulkMoveCollectionDialog(
            selectedCount = state.selectedItemIds.size,
            collections = state.allCollections.map { it.collection },
            onMoveTo = { targetId ->
                showBulkMoveDialog = false
                viewModel.bulkMoveToCollection(targetId)
            },
            onDismiss = { showBulkMoveDialog = false }
        )
    }

    if (showBulkTagDialog) {
        BulkAddTagsDialog(
            selectedCount = state.selectedItemIds.size,
            onApplyTags = { tags ->
                showBulkTagDialog = false
                viewModel.bulkAddTags(tags)
            },
            onDismiss = { showBulkTagDialog = false }
        )
    }

    val permDeleteId = pendingPermanentDeleteId
    if (permDeleteId != null) {
        VynxConfirmationDialog(
            title = "Delete permanently?",
            message = "This item will be permanently removed and cannot be recovered.",
            confirmLabel = "Delete forever",
            onConfirm = {
                pendingPermanentDeleteId = null
                viewModel.deleteItemPermanently(permDeleteId)
            },
            onDismiss = { pendingPermanentDeleteId = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun CollectionsContent(
    state: CollectionsUiState,
    onCreateNote: () -> Unit,
    onCreateSnippet: () -> Unit,
    onNewFolder: () -> Unit,
    onOpenTagManager: () -> Unit,
    onNavigateUp: () -> Unit,
    onOpenCollection: (String?) -> Unit,
    onEditCollection: (WorkspaceCollection) -> Unit,
    onDeleteCollection: (CollectionSummary) -> Unit,
    onReorderCollection: (String, Boolean) -> Unit,
    onSelectFilter: (OrganizationFilter) -> Unit,
    onSelectTag: (String?) -> Unit,
    onCycleSort: () -> Unit,
    onEntryClick: (WorkspaceEntry) -> Unit,
    onEntryLongClick: (WorkspaceEntry) -> Unit,
    onCopyEntry: (WorkspaceEntry) -> Unit,
    onRestoreFromTrash: (String) -> Unit,
    onRequestPermanentDelete: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkMove: () -> Unit,
    onBulkTag: () -> Unit,
    onBulkArchive: () -> Unit,
    onBulkTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Bulk selection bar OR creation action bar
        if (state.selectedItemIds.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClearSelection) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "Clear selection")
                    }
                    Text(
                        text = "${state.selectedItemIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onBulkMove) {
                        Icon(
                            imageVector = VynxIcons.DriveFileMove,
                            contentDescription = "Move to folder"
                        )
                    }
                    IconButton(onClick = onBulkTag) {
                        Icon(imageVector = VynxIcons.Label, contentDescription = "Add tags")
                    }
                    IconButton(onClick = onBulkArchive) {
                        Icon(imageVector = VynxIcons.Archive, contentDescription = "Archive")
                    }
                    IconButton(onClick = onBulkTrash) {
                        Icon(
                            imageVector = VynxIcons.DeleteOutline,
                            contentDescription = "Move to Trash",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Button(
                        onClick = onCreateNote,
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = VynxIcons.NoteAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Note")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onCreateSnippet,
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = VynxIcons.Code, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Snippet")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onNewFolder,
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = VynxIcons.CreateNewFolder, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Folder")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onOpenTagManager,
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = VynxIcons.Label, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tags")
                    }
                }
            }
        }

        // Breadcrumb bar when inside a folder
        if (state.currentCollectionId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateUp) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Parent folder"
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        TextButton(onClick = { onOpenCollection(null) }) {
                            Text("All Folders")
                        }
                    }
                    items(state.breadcrumbs, key = { it.id }, contentType = { "breadcrumb" }) { crumb ->
                        Text(text = "/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { onOpenCollection(crumb.id) }) {
                            Text(crumb.name)
                        }
                    }
                }
            }
        }

        // Category + sort chips (at root)
        if (state.currentCollectionId == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(OrganizationFilter.entries, key = { it.name }, contentType = { "filter_chip" }) { filter ->
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = onCycleSort,
                        leadingIcon = {
                            Icon(
                                imageVector = VynxIcons.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(state.sortOrder.label) }
                    )
                }
            }
        }

        // Tag filter row
        if (state.tags.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.tags, key = { it.tag.id }, contentType = { "filter_chip" }) { tagSummary ->
                    FilterChip(
                        selected = state.selectedTagId == tagSummary.tag.id,
                        onClick = { onSelectTag(tagSummary.tag.id) },
                        label = { Text("#${tagSummary.tag.name} (${tagSummary.itemCount})") }
                    )
                }
            }
        }

        val showFolders = state.selectedFilter == OrganizationFilter.ALL || state.currentCollectionId != null
        val visibleFolders = if (showFolders) state.childCollections else emptyList()

        if (visibleFolders.isEmpty() && state.entries.isEmpty()) {
            VynxEmptyState(
                icon = VynxIcons.Folder,
                title = if (state.currentCollectionId != null) {
                    "This folder is empty"
                } else {
                    "No items in ${state.selectedFilter.label}"
                },
                description = "Create a note, save a code snippet, or organize items into nested folders and tags.",
                primaryActionLabel = "New Note",
                onPrimaryAction = onCreateNote,
                secondaryActionLabel = "New Folder",
                onSecondaryAction = onNewFolder
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleFolders.isNotEmpty()) {
                    item(key = "hdr_folders", contentType = "header") {
                        Text(
                            text = if (state.currentCollectionId == null) "Folders" else "Sub-folders",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(
                        items = visibleFolders,
                        key = { "folder_${it.collection.id}" },
                        contentType = { "folder_card" }
                    ) { summary ->
                        FolderRowCard(
                            summary = summary,
                            canMoveUp = summary != visibleFolders.first(),
                            canMoveDown = summary != visibleFolders.last(),
                            onOpen = { onOpenCollection(summary.collection.id) },
                            onMoveUp = { onReorderCollection(summary.collection.id, true) },
                            onMoveDown = { onReorderCollection(summary.collection.id, false) },
                            onEdit = { onEditCollection(summary.collection) },
                            onDelete = { onDeleteCollection(summary) }
                        )
                    }
                }

                if (state.entries.isNotEmpty()) {
                    item(key = "hdr_items", contentType = "header") {
                        Text(
                            text = if (state.currentCollectionId != null) "Items in folder" else "Items",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = if (visibleFolders.isNotEmpty()) 6.dp else 0.dp)
                        )
                    }
                    items(
                        items = state.entries,
                        key = { "item_${it.item.id}" },
                        contentType = { "entry_card" }
                    ) { entry ->
                        val isSelected = entry.item.id in state.selectedItemIds
                        WorkspaceEntryCard(
                            entry = entry,
                            compact = state.compactView,
                            selected = isSelected,
                            onClick = { onEntryClick(entry) },
                            onLongClick = { onEntryLongClick(entry) },
                            onCopy = { onCopyEntry(entry) },
                            onRestore = { onRestoreFromTrash(entry.item.id) },
                            onDeleteForever = { onRequestPermanentDelete(entry.item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRowCard(
    summary: CollectionSummary,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val countSubtitle = buildString {
        append("${summary.activeItemCount} item(s)")
        if (summary.childCollectionCount > 0) {
            append(" · ${summary.childCollectionCount} sub-folder(s)")
        }
        if (summary.collection.description.isNotBlank()) {
            append(" · ${summary.collection.description}")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        VynxCollectionCard(
            collection = summary.collection,
            subtitleOverride = countSubtitle,
            onClick = onOpen
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            if (canMoveUp) {
                IconButton(onClick = onMoveUp) {
                    Icon(
                        imageVector = VynxIcons.ArrowUpward,
                        contentDescription = "Move folder up",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (canMoveDown) {
                IconButton(onClick = onMoveDown) {
                    Icon(
                        imageVector = VynxIcons.ArrowDownward,
                        contentDescription = "Move folder down",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit folder",
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = VynxIcons.DeleteOutline,
                    contentDescription = "Delete folder",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun WorkspaceEntryCard(
    entry: WorkspaceEntry,
    compact: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopy: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit
) {
    val item = entry.item
    val isInTrash = item.deletedAt != null

    VynxCard(
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ContentTypeBadgeIcon(contentType = item.contentType)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title.ifBlank { "Untitled" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatRelativeTimestamp(item.updatedAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.pinned) {
                    Icon(
                        imageVector = VynxIcons.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (!isInTrash) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = VynxIcons.ContentCopy,
                            contentDescription = "Copy text",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!compact && item.textContent.isNotBlank()) {
                val bodyStyle = if (item.contentType == ContentType.CODE_SNIPPET) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                }
                VynxLinkedText(
                    text = item.textContent,
                    style = bodyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VynxTagChip(
                        label = when (item.contentType) {
                            ContentType.CODE_SNIPPET -> item.languageLabel?.takeIf { it.isNotBlank() } ?: "Code"
                            ContentType.MARKDOWN -> "Markdown"
                            ContentType.NOTE -> "Note"
                            ContentType.CLIPBOARD -> "Clipboard"
                            else -> item.contentType.name.lowercase().replace('_', ' ')
                        }
                    )
                    if (entry.collection != null) {
                        VynxTagChip(label = entry.collection.name)
                    }
                    entry.tags.take(3).forEach { tag ->
                        VynxTagChip(label = "#${tag.name}")
                    }
                }

                if (isInTrash) {
                    Row {
                        IconButton(onClick = onRestore) {
                            Icon(
                                imageVector = VynxIcons.RestoreFromTrash,
                                contentDescription = "Restore item",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onDeleteForever) {
                            Icon(
                                imageVector = VynxIcons.DeleteOutline,
                                contentDescription = "Delete permanently",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}
