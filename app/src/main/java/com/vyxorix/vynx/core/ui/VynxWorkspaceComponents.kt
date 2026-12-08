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

package com.vyxorix.vynx.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vyxorix.vynx.core.designsystem.LocalVynxChipBorder
import com.vyxorix.vynx.core.designsystem.LocalVynxChipContainerColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.domain.model.ContentItem
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.WorkspaceCollection

/**
 * Clickable search entry bar used on Home and overview screens.
 */
@Composable
fun VynxSearchBar(
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    VynxCard(
        onClick = onClick,
        modifier = modifier
            .sizeIn(minHeight = 52.dp)
            .semantics {
                role = Role.Button
                contentDescription = placeholder
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Amber-tinted pill chip for tags, languages, and content-type badges.
 */
@Composable
fun VynxTagChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = LocalVynxChipContainerColor.current,
        border = LocalVynxChipBorder.current
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Reusable row for Settings screens.
 */
@Composable
fun VynxSettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    VynxCard(
        onClick = onClick,
        modifier = modifier.sizeIn(minHeight = 56.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

/**
 * Rich card displaying an ordinary workspace [ContentItem] with icon, timestamp, and copy action.
 */
@Composable
fun VynxContentCard(
    item: ContentItem,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onCopyClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    VynxCard(
        onClick = onClick,
        modifier = modifier
    ) {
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
                    val formattedDate = remember(item.updatedAt) {
                        formatRelativeTimestamp(item.updatedAt)
                    }
                    Text(
                        text = formattedDate,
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
                if (onCopyClick != null) {
                    IconButton(onClick = onCopyClick) {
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
                val previewStyle = if (item.contentType == ContentType.CODE_SNIPPET) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                }
                val previewText = remember(item.id, item.updatedAt, item.textContent.length) {
                    if (item.textContent.length > 220) item.textContent.take(220) else item.textContent
                }
                VynxLinkedText(
                    text = previewText,
                    style = previewStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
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
            }
        }
    }
}

@Composable
fun ContentTypeBadgeIcon(
    contentType: ContentType,
    modifier: Modifier = Modifier
) {
    val icon = when (contentType) {
        ContentType.CLIPBOARD -> VynxIcons.ContentPaste
        ContentType.NOTE -> VynxIcons.Description
        ContentType.MARKDOWN -> VynxIcons.Article
        ContentType.CODE_SNIPPET -> VynxIcons.Code
        ContentType.URL -> VynxIcons.Link
        else -> VynxIcons.InsertDriveFile
    }
    Surface(
        modifier = modifier.size(34.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

fun collectionIconForName(iconName: String?): ImageVector = when (iconName) {
    "code" -> VynxIcons.Code
    "note" -> VynxIcons.Description
    "bookmark" -> VynxIcons.Bookmark
    "work" -> VynxIcons.WorkOutline
    "star" -> VynxIcons.StarOutline
    "terminal" -> VynxIcons.Terminal
    "idea" -> VynxIcons.Lightbulb
    else -> VynxIcons.Folder
}

/**
 * Card displaying a [WorkspaceCollection] with optional custom color and icon.
 */
@Composable
fun VynxCollectionCard(
    collection: WorkspaceCollection,
    modifier: Modifier = Modifier,
    subtitleOverride: String? = null,
    onClick: (() -> Unit)? = null
) {
    val accent = collection.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    VynxCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = collectionIconForName(collection.iconName),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = collection.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = subtitleOverride ?: collection.description
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (collection.pinned) {
                Icon(
                    imageVector = VynxIcons.PushPin,
                    contentDescription = "Pinned collection",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (collection.favorite) {
                Icon(
                    imageVector = VynxIcons.BookmarkBorder,
                    contentDescription = "Favorite collection",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
