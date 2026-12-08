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

package com.vyxorix.vynx.feature.search

import com.vyxorix.vynx.core.ui.VynxIcons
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxErrorState
import com.vyxorix.vynx.core.ui.VynxLinkedText
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxTagChip
import com.vyxorix.vynx.core.ui.ContentTypeBadgeIcon
import com.vyxorix.vynx.core.ui.collectionIconForName
import com.vyxorix.vynx.core.ui.formatRelativeTimestamp
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.SearchCollectionFilter
import com.vyxorix.vynx.domain.model.SearchContentTypeFilter
import com.vyxorix.vynx.domain.model.SearchHistoryItem
import com.vyxorix.vynx.domain.model.SearchHit
import com.vyxorix.vynx.domain.model.SearchSortOrder
import com.vyxorix.vynx.domain.model.Tag
import com.vyxorix.vynx.domain.model.WorkspaceCollection
import com.vyxorix.vynx.domain.model.WorkspaceEntry
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenNoteItem: (WorkspaceEntry) -> Unit,
    onOpenClipboardTab: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowSnackbar: suspend (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var previewEntry by remember { mutableStateOf<WorkspaceEntry?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SearchInputAndFilters(
            state = state,
            onQueryChange = viewModel::updateQuery,
            onSubmitSearch = viewModel::submitSearch,
            onSelectContentType = viewModel::selectContentTypeFilter,
            onSelectCollection = viewModel::selectCollectionFilter,
            onSelectTag = viewModel::selectTagFilter,
            onToggleArchived = viewModel::toggleIncludeArchived,
            onSelectSortOrder = viewModel::selectSortOrder,
            onResetFilters = viewModel::resetFilters
        )

        when {
            state.errorMessage != null -> {
                VynxErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = viewModel::clearAll,
                    modifier = Modifier.weight(1f)
                )
            }

            !state.isExecutable -> {
                SearchDiscoveryView(
                    recentSearches = state.recentSearches,
                    searchHistoryEnabled = state.searchHistoryEnabled,
                    collections = state.collections,
                    tags = state.tags,
                    onApplyRecentSearch = viewModel::applyRecentSearch,
                    onRemoveHistoryItem = viewModel::removeSearchHistoryItem,
                    onClearHistory = viewModel::clearSearchHistory,
                    onSelectCollection = { colId ->
                        viewModel.selectCollectionFilter(SearchCollectionFilter.Specific(colId))
                    },
                    onSelectTag = viewModel::selectTagFilter,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            state.isLoading &&
                state.results.items.isEmpty() &&
                state.results.matchingCollections.isEmpty() &&
                state.results.matchingTemplates.isEmpty() -> {
                VynxLoadingState(
                    label = "Searching workspace…",
                    modifier = Modifier.weight(1f)
                )
            }

            state.results.items.isEmpty() &&
                state.results.matchingCollections.isEmpty() &&
                state.results.matchingTemplates.isEmpty() -> {
                VynxEmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No matching results",
                    description = "Nothing in your ordinary workspace matched these terms and filters. Vault items are kept isolated.",
                    primaryActionLabel = "Clear search",
                    onPrimaryAction = viewModel::clearAll,
                    secondaryActionLabel = if (state.request.hasActiveFilters) "Reset filters" else null,
                    onSecondaryAction = if (state.request.hasActiveFilters) viewModel::resetFilters else null,
                    modifier = Modifier.weight(1f)
                )
            }

            else -> {
                SearchResultsList(
                    state = state,
                    onFilterByCollection = viewModel::filterByMatchedCollection,
                    onCopyTemplate = { template ->
                        val copied = AndroidClipboardHelper.copyText(
                            context = context,
                            label = template.name,
                            text = template.content
                        )
                        scope.launch {
                            onShowSnackbar(
                                if (copied) "Copied template to clipboard" else "Unable to copy template",
                                null,
                                null
                            )
                        }
                    },
                    onCopyItem = { entry ->
                        val copied = AndroidClipboardHelper.copyText(
                            context = context,
                            label = entry.item.title,
                            text = entry.item.textContent
                        )
                        scope.launch {
                            onShowSnackbar(
                                if (copied) "Copied to clipboard" else "Unable to copy text",
                                null,
                                null
                            )
                        }
                    },
                    onClickHit = { hit ->
                        viewModel.submitSearch()
                        val type = hit.entry.item.contentType
                        if (type == ContentType.NOTE ||
                            type == ContentType.MARKDOWN ||
                            type == ContentType.CODE_SNIPPET ||
                            type == ContentType.TEXT ||
                            type == ContentType.TEMPLATE
                        ) {
                            onOpenNoteItem(hit.entry)
                        } else {
                            previewEntry = hit.entry
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val currentPreview = previewEntry
    if (currentPreview != null) {
        SearchItemPreviewSheet(
            entry = currentPreview,
            onCopy = {
                val copied = AndroidClipboardHelper.copyText(
                    context = context,
                    label = currentPreview.item.title,
                    text = currentPreview.item.textContent
                )
                scope.launch {
                    onShowSnackbar(
                        if (copied) "Copied to clipboard" else "Unable to copy text",
                        null,
                        null
                    )
                }
            },
            onShare = {
                AndroidClipboardHelper.shareText(
                    context = context,
                    title = currentPreview.item.title,
                    text = currentPreview.item.textContent
                )
            },
            onOpenInClipboard = if (currentPreview.item.contentType == ContentType.CLIPBOARD) {
                {
                    previewEntry = null
                    onOpenClipboardTab()
                }
            } else {
                null
            },
            onDismiss = { previewEntry = null }
        )
    }
}

@Composable
private fun SearchInputAndFilters(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectContentType: (SearchContentTypeFilter) -> Unit,
    onSelectCollection: (SearchCollectionFilter) -> Unit,
    onSelectTag: (String?) -> Unit,
    onToggleArchived: () -> Unit,
    onSelectSortOrder: (SearchSortOrder) -> Unit,
    onResetFilters: () -> Unit
) {
    var collectionMenuOpen by remember { mutableStateOf(false) }
    var tagMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = state.query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search clipboard, notes, code, tags…") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = {
            if (state.query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search query"
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
        modifier = Modifier.fillMaxWidth()
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(SearchContentTypeFilter.entries, key = { it.name }) { typeFilter ->
            FilterChip(
                selected = state.contentTypeFilter == typeFilter,
                onClick = { onSelectContentType(typeFilter) },
                label = { Text(typeFilter.label) }
            )
        }
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
            val collectionLabel = when (val colFilter = state.collectionFilter) {
                SearchCollectionFilter.All -> "Collection"
                SearchCollectionFilter.Unassigned -> "Unassigned"
                is SearchCollectionFilter.Specific -> state.collections
                    .firstOrNull { it.id == colFilter.collectionId }?.name ?: "Collection"
            }
            Box {
                FilterChip(
                    selected = state.collectionFilter != SearchCollectionFilter.All,
                    onClick = { collectionMenuOpen = true },
                    leadingIcon = {
                        Icon(
                            imageVector = VynxIcons.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(collectionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                DropdownMenu(
                    expanded = collectionMenuOpen,
                    onDismissRequest = { collectionMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("All collections") },
                        onClick = {
                            onSelectCollection(SearchCollectionFilter.All)
                            collectionMenuOpen = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Unassigned only") },
                        onClick = {
                            onSelectCollection(SearchCollectionFilter.Unassigned)
                            collectionMenuOpen = false
                        }
                    )
                    state.collections.forEach { collection ->
                        DropdownMenuItem(
                            text = { Text(collection.name) },
                            onClick = {
                                onSelectCollection(SearchCollectionFilter.Specific(collection.id))
                                collectionMenuOpen = false
                            }
                        )
                    }
                }
            }
        }

        item {
            val tagLabel = state.tagId?.let { id ->
                state.tags.firstOrNull { it.id == id }?.let { "#${it.name}" }
            } ?: "Tag"
            Box {
                FilterChip(
                    selected = state.tagId != null,
                    onClick = { tagMenuOpen = true },
                    leadingIcon = {
                        Icon(
                            imageVector = VynxIcons.Tag,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(tagLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                DropdownMenu(
                    expanded = tagMenuOpen,
                    onDismissRequest = { tagMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("All tags") },
                        onClick = {
                            onSelectTag(null)
                            tagMenuOpen = false
                        }
                    )
                    state.tags.forEach { tag ->
                        DropdownMenuItem(
                            text = { Text("#${tag.name}") },
                            onClick = {
                                onSelectTag(tag.id)
                                tagMenuOpen = false
                            }
                        )
                    }
                }
            }
        }

        item {
            Box {
                FilterChip(
                    selected = state.sortOrder != SearchSortOrder.RELEVANCE,
                    onClick = { sortMenuOpen = true },
                    leadingIcon = {
                        Icon(
                            imageVector = VynxIcons.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(state.sortOrder.label) }
                )
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false }
                ) {
                    SearchSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(order.label) },
                            onClick = {
                                onSelectSortOrder(order)
                                sortMenuOpen = false
                            }
                        )
                    }
                }
            }
        }

        item {
            FilterChip(
                selected = state.includeArchived,
                onClick = onToggleArchived,
                leadingIcon = {
                    Icon(
                        imageVector = VynxIcons.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Include archived") }
            )
        }

        if (state.request.hasActiveFilters) {
            item {
                TextButton(onClick = onResetFilters) {
                    Text("Reset")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchDiscoveryView(
    recentSearches: List<SearchHistoryItem>,
    searchHistoryEnabled: Boolean,
    collections: List<WorkspaceCollection>,
    tags: List<Tag>,
    onApplyRecentSearch: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSelectCollection: (String) -> Unit,
    onSelectTag: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            VynxCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Universal search",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Search across clipboard history, notes, markdown, code snippets, collections, tags, URLs, and templates. Vault items remain strictly excluded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = VynxIcons.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Recent searches",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (recentSearches.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) {
                            Text("Clear")
                        }
                    } else if (!searchHistoryEnabled) {
                        TextButton(onClick = onOpenSettings) {
                            Text("Settings")
                        }
                    }
                }

                when {
                    !searchHistoryEnabled && recentSearches.isEmpty() -> {
                        Text(
                            text = "Search history is disabled in Settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    recentSearches.isEmpty() -> {
                        Text(
                            text = "Submit a search query or open a result to keep quick history locally.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentSearches.forEach { entry ->
                                InputChip(
                                    selected = false,
                                    onClick = { onApplyRecentSearch(entry.query) },
                                    label = { Text(entry.query, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { onRemoveHistoryItem(entry.query) },
                                            modifier = Modifier.size(18.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Remove ${entry.query}",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (collections.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Filter by collection",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        collections.take(8).forEach { col ->
                            FilterChip(
                                selected = false,
                                onClick = { onSelectCollection(col.id) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = collectionIconForName(col.iconName),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(col.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        }

        if (tags.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Filter by tag",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tags.take(12).forEach { tag ->
                            FilterChip(
                                selected = false,
                                onClick = { onSelectTag(tag.id) },
                                label = { Text("#${tag.name}") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultsList(
    state: SearchUiState,
    onFilterByCollection: (String) -> Unit,
    onCopyTemplate: (com.vyxorix.vynx.domain.model.WorkspaceTemplate) -> Unit,
    onCopyItem: (WorkspaceEntry) -> Unit,
    onClickHit: (SearchHit) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasQuery = state.query.isNotBlank()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.results.matchingCollections.isNotEmpty()) {
            item(key = "matching-collections", contentType = "collection_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Matching collections",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.results.matchingCollections, key = { "col-${it.id}" }) { col ->
                            FilterChip(
                                selected = false,
                                onClick = { onFilterByCollection(col.id) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = collectionIconForName(col.iconName),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(col.name) }
                            )
                        }
                    }
                }
            }
        }

        if (state.results.matchingTemplates.isNotEmpty()) {
            item(key = "matching-templates", contentType = "template_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Matching templates",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.results.matchingTemplates, key = { "tpl-${it.id}" }) { template ->
                            FilterChip(
                                selected = false,
                                onClick = { onCopyTemplate(template) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = VynxIcons.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("${template.name} (${template.category})") }
                            )
                        }
                    }
                }
            }
        }

        item(key = "result-count-header", contentType = "header") {
            val count = state.results.items.size
            Text(
                text = if (count == 1) "1 result" else "$count results",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(
            items = state.results.items,
            key = { it.entry.item.id },
            contentType = { "search_card" }
        ) { hit ->
            SearchResultCard(
                hit = hit,
                showMatchLabel = hasQuery,
                compact = state.compactView,
                onCopy = { onCopyItem(hit.entry) },
                onClick = { onClickHit(hit) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultCard(
    hit: SearchHit,
    showMatchLabel: Boolean,
    compact: Boolean,
    onCopy: () -> Unit,
    onClick: () -> Unit
) {
    val entry = hit.entry
    val item = entry.item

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
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = VynxIcons.ContentCopy,
                        contentDescription = "Copy text",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!compact && item.textContent.isNotBlank()) {
                val previewStyle = if (item.contentType == ContentType.CODE_SNIPPET) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                }
                VynxLinkedText(
                    text = item.textContent,
                    style = previewStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val typeLabel = when (item.contentType) {
                    ContentType.CODE_SNIPPET -> item.languageLabel?.takeIf { it.isNotBlank() } ?: "Code"
                    ContentType.MARKDOWN -> "Markdown"
                    ContentType.NOTE -> "Note"
                    ContentType.CLIPBOARD -> "Clipboard"
                    ContentType.URL -> "URL"
                    ContentType.DOCUMENT, ContentType.FILE, ContentType.IMAGE -> "File"
                    ContentType.TEMPLATE, ContentType.WORKFLOW -> "Template"
                    ContentType.TEXT -> "Text"
                }
                VynxTagChip(label = typeLabel)

                if (showMatchLabel && hit.matchSourceLabel.isNotBlank() && hit.matchSourceLabel != typeLabel) {
                    VynxTagChip(label = "Match: ${hit.matchSourceLabel}")
                }
                if (item.archived) {
                    VynxTagChip(label = "Archived")
                }
                if (entry.collection != null) {
                    VynxTagChip(label = entry.collection.name)
                }
                entry.tags.take(3).forEach { tag ->
                    VynxTagChip(label = "#${tag.name}")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SearchItemPreviewSheet(
    entry: WorkspaceEntry,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenInClipboard: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val item = entry.item

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = item.title.ifBlank { "Search result" },
                style = MaterialTheme.typography.titleLarge
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectionContainer {
                    VynxLinkedText(
                        text = item.textContent,
                        style = if (item.contentType == ContentType.CODE_SNIPPET) {
                            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (entry.collection != null) {
                        VynxTagChip(label = entry.collection.name)
                    }
                    entry.tags.forEach { tag ->
                        VynxTagChip(label = "#${tag.name}")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCopy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(VynxIcons.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
            }

            if (onOpenInClipboard != null) {
                TextButton(
                    onClick = onOpenInClipboard,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Manage in Clipboard")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
