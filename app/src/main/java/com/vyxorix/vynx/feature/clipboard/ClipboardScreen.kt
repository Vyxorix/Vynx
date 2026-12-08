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

import com.vyxorix.vynx.core.ui.VynxIcons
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxConfirmationDialog
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxErrorState
import com.vyxorix.vynx.core.ui.VynxLinkedText
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.core.ui.ContentTypeBadgeIcon
import com.vyxorix.vynx.core.ui.formatRelativeTimestamp
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.ClipboardEntry
import com.vyxorix.vynx.domain.model.ClipboardFilter
import com.vyxorix.vynx.domain.model.SharedTextPayload
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.vynx.platform.clipboard.ClipboardReadResult

private sealed interface EditorTarget {
    data class Create(
        val initialTitle: String = "",
        val initialText: String = "",
        val source: CaptureSource = CaptureSource.MANUAL
    ) : EditorTarget

    data class Edit(val entry: ClipboardEntry) : EditorTarget
}

@Composable
fun ClipboardScreen(
    viewModel: ClipboardViewModel,
    pendingSharedText: SharedTextPayload?,
    onSharedTextConsumed: () -> Unit,
    openManualCaptureSignal: Boolean,
    onManualCaptureConsumed: () -> Unit,
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var editorTarget by remember { mutableStateOf<EditorTarget?>(null) }
    var selectedDetailEntryId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    LaunchedEffect(pendingSharedText) {
        if (pendingSharedText != null) {
            editorTarget = EditorTarget.Create(
                initialTitle = pendingSharedText.title.orEmpty(),
                initialText = pendingSharedText.text,
                source = CaptureSource.SHARE_SHEET
            )
            onSharedTextConsumed()
        }
    }

    LaunchedEffect(openManualCaptureSignal) {
        if (openManualCaptureSignal) {
            editorTarget = EditorTarget.Create()
            onManualCaptureConsumed()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ClipboardUiEvent.ShowMessage -> {
                    val undoId = event.undoTrashItemId
                    onShowSnackbar(
                        event.message,
                        if (undoId != null) "Undo" else null,
                        if (undoId != null) {
                            { viewModel.restoreFromTrash(undoId) }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    val captureSystemClipboard: () -> Unit = {
        when (val result = AndroidClipboardHelper.readPrimaryText(context)) {
            is ClipboardReadResult.Success -> viewModel.captureFromSystemClipboard(result.text)
            ClipboardReadResult.Empty -> viewModel.notifyMessage("System clipboard is empty")
            ClipboardReadResult.Unavailable -> viewModel.notifyMessage("Clipboard content unavailable or non-text")
        }
    }

    when {
        state.isLoading -> VynxLoadingState(label = "Loading clipboard history…", modifier = modifier)
        state.errorMessage != null -> VynxErrorState(
            message = state.errorMessage.orEmpty(),
            modifier = modifier
        )
        else -> ClipboardContent(
            state = state,
            onCaptureSystemClipboard = captureSystemClipboard,
            onOpenManualCapture = { editorTarget = EditorTarget.Create() },
            onSelectFilter = viewModel::selectFilter,
            onQueryChange = viewModel::updateSearchQuery,
            onSelectCollection = viewModel::selectCollectionFilter,
            onSelectTag = viewModel::selectTagFilter,
            onClearFilters = viewModel::clearFilters,
            onEmptyTrash = { confirmEmptyTrash = true },
            onEntryClick = { selectedDetailEntryId = it.item.id },
            onCopyEntry = { entry ->
                if (AndroidClipboardHelper.copyText(context, entry.item.title, entry.item.textContent)) {
                    viewModel.markCopied(entry)
                } else {
                    viewModel.notifyMessage("Unable to copy to system clipboard")
                }
            },
            onShareEntry = { entry ->
                AndroidClipboardHelper.shareText(context, entry.item.title, entry.item.textContent)
            },
            onTogglePin = viewModel::togglePinned,
            onToggleFavorite = viewModel::toggleFavorite,
            modifier = modifier
        )
    }

    val detailEntry = selectedDetailEntryId?.let { id ->
        state.entries.firstOrNull { it.item.id == id }
    }
    if (detailEntry != null) {
        ClipboardDetailSheet(
            entry = detailEntry,
            onCopy = {
                if (AndroidClipboardHelper.copyText(context, detailEntry.item.title, detailEntry.item.textContent)) {
                    viewModel.markCopied(detailEntry)
                } else {
                    viewModel.notifyMessage("Unable to copy to system clipboard")
                }
            },
            onShare = {
                AndroidClipboardHelper.shareText(
                    context,
                    detailEntry.item.title,
                    detailEntry.item.textContent
                )
            },
            onEdit = {
                selectedDetailEntryId = null
                editorTarget = EditorTarget.Edit(detailEntry)
            },
            onTogglePin = { viewModel.togglePinned(detailEntry) },
            onToggleFavorite = { viewModel.toggleFavorite(detailEntry) },
            onToggleArchive = {
                viewModel.toggleArchived(detailEntry)
                selectedDetailEntryId = null
            },
            onMoveToTrash = {
                viewModel.moveToTrash(detailEntry)
                selectedDetailEntryId = null
            },
            onRestoreFromTrash = {
                viewModel.restoreFromTrash(detailEntry.item.id)
                selectedDetailEntryId = null
            },
            onDeletePermanently = {
                pendingDeleteId = detailEntry.item.id
            },
            onDismiss = { selectedDetailEntryId = null }
        )
    }

    when (val target = editorTarget) {
        is EditorTarget.Create -> {
            ClipboardEditorSheet(
                titleHeading = if (target.source == CaptureSource.SHARE_SHEET) {
                    "Save shared text"
                } else {
                    "New clipboard entry"
                },
                initialTitle = target.initialTitle,
                initialText = target.initialText,
                initialCollectionId = null,
                initialTagsText = "",
                source = target.source,
                collections = state.collections,
                showAllowDuplicateOption = true,
                onCreateCollection = viewModel::createCollection,
                onSave = { title, text, collectionId, tagNames, allowDuplicate ->
                    viewModel.captureText(
                        text = text,
                        title = title,
                        source = target.source,
                        collectionId = collectionId,
                        tagNames = tagNames,
                        allowDuplicate = allowDuplicate
                    )
                    editorTarget = null
                },
                onDismiss = { editorTarget = null }
            )
        }
        is EditorTarget.Edit -> {
            ClipboardEditorSheet(
                titleHeading = "Edit clipboard entry",
                initialTitle = target.entry.item.title,
                initialText = target.entry.item.textContent,
                initialCollectionId = target.entry.item.collectionId,
                initialTagsText = target.entry.tags.joinToString(", ") { it.name },
                source = CaptureSource.entries.firstOrNull {
                    it.storageValue == target.entry.item.source
                } ?: CaptureSource.MANUAL,
                collections = state.collections,
                showAllowDuplicateOption = false,
                onCreateCollection = viewModel::createCollection,
                onSave = { title, text, collectionId, tagNames, _ ->
                    viewModel.updateEntry(
                        id = target.entry.item.id,
                        title = title,
                        textContent = text,
                        collectionId = collectionId,
                        tagNames = tagNames
                    )
                    editorTarget = null
                },
                onDismiss = { editorTarget = null }
            )
        }
        null -> Unit
    }

    if (pendingDeleteId != null) {
        VynxConfirmationDialog(
            title = "Delete permanently?",
            message = "This clipboard entry will be removed permanently and cannot be recovered.",
            confirmLabel = "Delete forever",
            onConfirm = {
                val id = pendingDeleteId
                pendingDeleteId = null
                selectedDetailEntryId = null
                if (id != null) viewModel.deletePermanently(id)
            },
            onDismiss = { pendingDeleteId = null }
        )
    }

    if (confirmEmptyTrash) {
        VynxConfirmationDialog(
            title = "Empty clipboard Trash?",
            message = "All trashed clipboard items will be permanently removed.",
            confirmLabel = "Empty Trash",
            onConfirm = {
                confirmEmptyTrash = false
                viewModel.emptyTrash()
            },
            onDismiss = { confirmEmptyTrash = false }
        )
    }
}

@Composable
private fun ClipboardContent(
    state: ClipboardUiState,
    onCaptureSystemClipboard: () -> Unit,
    onOpenManualCapture: () -> Unit,
    onSelectFilter: (ClipboardFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectCollection: (String?) -> Unit,
    onSelectTag: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onEmptyTrash: () -> Unit,
    onEntryClick: (ClipboardEntry) -> Unit,
    onCopyEntry: (ClipboardEntry) -> Unit,
    onShareEntry: (ClipboardEntry) -> Unit,
    onTogglePin: (ClipboardEntry) -> Unit,
    onToggleFavorite: (ClipboardEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Capture action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCaptureSystemClipboard,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 48.dp)
            ) {
                Icon(imageVector = VynxIcons.ContentPaste, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Capture clipboard")
            }
            OutlinedButton(
                onClick = onOpenManualCapture,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 48.dp)
            ) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Manual entry")
            }
        }

        // Inline search filter (search integration foundation)
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("Filter clipboard history…") },
            leadingIcon = {
                Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "Clear filter")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Bucket filter row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ClipboardFilter.entries, key = { it.name }, contentType = { "filter_chip" }) { filter ->
                FilterChip(
                    selected = state.selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        // Collection & tag quick filter strip
        if (state.collections.isNotEmpty() || state.tags.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.collections, key = { "col_${it.id}" }, contentType = { "filter_chip" }) { collection ->
                    FilterChip(
                        selected = state.selectedCollectionId == collection.id,
                        onClick = { onSelectCollection(collection.id) },
                        label = { Text(collection.name) }
                    )
                }
                items(state.tags, key = { "tag_${it.id}" }, contentType = { "filter_chip" }) { tag ->
                    FilterChip(
                        selected = state.selectedTagId == tag.id,
                        onClick = { onSelectTag(tag.id) },
                        label = { Text("#${tag.name}") }
                    )
                }
            }
        }

        if (state.selectedFilter == ClipboardFilter.TRASH && state.entries.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEmptyTrash) {
                    Icon(
                        imageVector = VynxIcons.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Empty Trash", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        val hasActiveSubFilters = state.searchQuery.isNotBlank() ||
            state.selectedCollectionId != null ||
            state.selectedTagId != null

        if (state.entries.isEmpty()) {
            val emptyTitle = when {
                hasActiveSubFilters -> "No matching entries"
                state.selectedFilter == ClipboardFilter.ACTIVE -> "No clipboard entries yet"
                state.selectedFilter == ClipboardFilter.PINNED -> "No pinned entries"
                state.selectedFilter == ClipboardFilter.FAVORITES -> "No favorite entries"
                state.selectedFilter == ClipboardFilter.ARCHIVED -> "Archive is empty"
                else -> "Trash is empty"
            }
            val emptyDescription = when {
                hasActiveSubFilters -> "Try clearing your search query or tag/collection filters."
                state.selectedFilter == ClipboardFilter.ACTIVE ->
                    "Tap Capture clipboard above to save your current system clipboard, add text manually, or share text into Vynx from any app."
                else -> "Items moved to ${state.selectedFilter.label} will appear here."
            }
            VynxEmptyState(
                icon = VynxIcons.ContentPaste,
                title = emptyTitle,
                description = emptyDescription,
                primaryActionLabel = when {
                    hasActiveSubFilters -> "Clear filters"
                    state.selectedFilter == ClipboardFilter.ACTIVE -> "Capture clipboard"
                    else -> null
                },
                onPrimaryAction = when {
                    hasActiveSubFilters -> onClearFilters
                    state.selectedFilter == ClipboardFilter.ACTIVE -> onCaptureSystemClipboard
                    else -> null
                },
                secondaryActionLabel = if (!hasActiveSubFilters && state.selectedFilter == ClipboardFilter.ACTIVE) {
                    "Add manually"
                } else {
                    null
                },
                onSecondaryAction = if (!hasActiveSubFilters && state.selectedFilter == ClipboardFilter.ACTIVE) {
                    onOpenManualCapture
                } else {
                    null
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = state.entries,
                    key = { it.item.id },
                    contentType = { "content_card" }
                ) { entry ->
                    ClipboardEntryCard(
                        entry = entry,
                        compact = state.compactView,
                        onClick = { onEntryClick(entry) },
                        onCopy = { onCopyEntry(entry) },
                        onShare = { onShareEntry(entry) },
                        onTogglePin = { onTogglePin(entry) },
                        onToggleFavorite = { onToggleFavorite(entry) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClipboardEntryCard(
    entry: ClipboardEntry,
    compact: Boolean,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val item = entry.item
    val isInTrash = item.deletedAt != null

    VynxCard(onClick = onClick) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 14.dp),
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
                        text = item.title.ifBlank { "Clipboard entry" },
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
                if (!isInTrash) {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = VynxIcons.PushPin,
                            contentDescription = if (item.pinned) "Unpin" else "Pin",
                            tint = if (item.pinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (item.favorite) {
                                Icons.Outlined.Favorite
                            } else {
                                Icons.Outlined.FavoriteBorder
                            },
                            contentDescription = if (item.favorite) "Unfavorite" else "Favorite",
                            tint = if (item.favorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            VynxLinkedText(
                text = item.textContent,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (compact) 1 else 3,
                overflow = TextOverflow.Ellipsis
            )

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
                    if (entry.collection != null) {
                        VynxTagChip(label = entry.collection.name)
                    }
                    entry.tags.take(3).forEach { tag ->
                        VynxTagChip(label = "#${tag.name}")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = VynxIcons.ContentCopy,
                            contentDescription = "Copy text",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share text",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
