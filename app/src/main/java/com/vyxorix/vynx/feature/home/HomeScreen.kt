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

package com.vyxorix.vynx.feature.home

import com.vyxorix.vynx.core.ui.VynxIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.common.UiState
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxCollectionCard
import com.vyxorix.vynx.core.ui.VynxContentCard
import com.vyxorix.vynx.core.ui.VynxEmptyState
import com.vyxorix.vynx.core.ui.VynxErrorState
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxSearchBar
import com.vyxorix.vynx.domain.model.ContentItem

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSearchClick: () -> Unit,
    onQuickCapture: () -> Unit,
    onCreateNote: () -> Unit,
    onOpenClipboard: () -> Unit,
    onOpenCollections: () -> Unit,
    onItemClick: (ContentItem) -> Unit,
    onCopyItem: (ContentItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (val current = state) {
        UiState.Loading -> VynxLoadingState(modifier = modifier)
        is UiState.Error -> VynxErrorState(message = current.message, modifier = modifier)
        is UiState.Ready -> HomeContent(
            data = current.data,
            onSearchClick = onSearchClick,
            onQuickCapture = onQuickCapture,
            onCreateNote = onCreateNote,
            onOpenClipboard = onOpenClipboard,
            onOpenCollections = onOpenCollections,
            onItemClick = onItemClick,
            onCopyItem = onCopyItem,
            modifier = modifier
        )
    }
}

@Composable
private fun HomeContent(
    data: HomeUiData,
    onSearchClick: () -> Unit,
    onQuickCapture: () -> Unit,
    onCreateNote: () -> Unit,
    onOpenClipboard: () -> Unit,
    onOpenCollections: () -> Unit,
    onItemClick: (ContentItem) -> Unit,
    onCopyItem: (ContentItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = data.summary
    val prefs = data.preferences
    val hasWorkspaceData = summary.totalActiveItems > 0 || summary.totalCollections > 0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            VynxSearchBar(
                placeholder = "Search workspace…",
                onClick = onSearchClick
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCreateNote,
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                ) {
                    Icon(imageVector = VynxIcons.NoteAdd, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Note")
                }
                OutlinedButton(
                    onClick = onQuickCapture,
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                ) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quick clip")
                }
            }
        }

        item {
            WorkspaceOverviewCard(
                activeItems = summary.totalActiveItems,
                collections = summary.totalCollections,
                tags = summary.totalTags
            )
        }

        if (!hasWorkspaceData) {
            item(key = "empty_home", contentType = "empty") {
                VynxEmptyState(
                    icon = VynxIcons.DashboardCustomize,
                    title = "Your offline workspace is ready",
                    description = "Create a note or snippet, capture from your clipboard, or organize folders locally on your device.",
                    fillHeight = false,
                    primaryActionLabel = "Open Clipboard",
                    onPrimaryAction = onOpenClipboard,
                    secondaryActionLabel = "Browse Collections",
                    onSecondaryAction = onOpenCollections,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            if (prefs.showPinnedSectionOnHome && summary.pinnedItems.isNotEmpty()) {
                item(key = "hdr_pinned", contentType = "header") {
                    SectionHeader(title = "Pinned")
                }
                items(
                    items = summary.pinnedItems,
                    key = { "pinned_${it.id}" },
                    contentType = { "content_card" }
                ) { item ->
                    VynxContentCard(
                        item = item,
                        compact = prefs.compactViewEnabled,
                        onCopyClick = { onCopyItem(item) },
                        onClick = { onItemClick(item) }
                    )
                }
            }

            if (prefs.showRecentSectionOnHome && summary.recentItems.isNotEmpty()) {
                item(key = "hdr_recent", contentType = "header") {
                    SectionHeader(title = "Recent items")
                }
                items(
                    items = summary.recentItems,
                    key = { "recent_${it.id}" },
                    contentType = { "content_card" }
                ) { item ->
                    VynxContentCard(
                        item = item,
                        compact = prefs.compactViewEnabled,
                        onCopyClick = { onCopyItem(item) },
                        onClick = { onItemClick(item) }
                    )
                }
            }

            if (summary.favoriteCollections.isNotEmpty()) {
                item(key = "hdr_fav_cols", contentType = "header") {
                    SectionHeader(title = "Favorite collections")
                }
                items(
                    items = summary.favoriteCollections,
                    key = { "collection_${it.id}" },
                    contentType = { "collection_card" }
                ) { collection ->
                    VynxCollectionCard(
                        collection = collection,
                        onClick = onOpenCollections
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceOverviewCard(
    activeItems: Int,
    collections: Int,
    tags: Int
) {
    VynxCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Workspace Overview",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricTile(label = "Items", value = activeItems.toString())
                MetricTile(label = "Collections", value = collections.toString())
                MetricTile(label = "Tags", value = tags.toString())
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String
) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 4.dp)
    )
}
