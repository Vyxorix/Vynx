package com.vyxorix.clyro.core.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WorkOutline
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
import com.vyxorix.clyro.domain.model.ContentItem
import com.vyxorix.clyro.domain.model.ContentType
import com.vyxorix.clyro.domain.model.WorkspaceCollection

/**
 * Clickable search entry bar used on Home and overview screens.
 */
@Composable
fun ClyroSearchBar(
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClyroCard(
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
fun ClyroTagChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        )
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
fun ClyroSettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ClyroCard(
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
fun ClyroContentCard(
    item: ContentItem,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onCopyClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    ClyroCard(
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
                        overflow = TextOverflow.Ellipsis
                    )
                    val formattedDate = remember(item.updatedAt) {
                        formatRelativeTimestamp(item.updatedAt)
                    }
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.pinned) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (onCopyClick != null) {
                    IconButton(onClick = onCopyClick) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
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
                Text(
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
                ClyroTagChip(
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
        ContentType.CLIPBOARD -> Icons.Outlined.ContentPaste
        ContentType.NOTE -> Icons.Outlined.Description
        ContentType.MARKDOWN -> Icons.AutoMirrored.Outlined.Article
        ContentType.CODE_SNIPPET -> Icons.Outlined.Code
        ContentType.URL -> Icons.Outlined.Link
        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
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
    "code" -> Icons.Outlined.Code
    "note" -> Icons.Outlined.Description
    "bookmark" -> Icons.Outlined.Bookmark
    "work" -> Icons.Outlined.WorkOutline
    "star" -> Icons.Outlined.StarOutline
    "terminal" -> Icons.Outlined.Terminal
    "idea" -> Icons.Outlined.Lightbulb
    else -> Icons.Outlined.Folder
}

/**
 * Card displaying a [WorkspaceCollection] with optional custom color and icon.
 */
@Composable
fun ClyroCollectionCard(
    collection: WorkspaceCollection,
    modifier: Modifier = Modifier,
    subtitleOverride: String? = null,
    onClick: (() -> Unit)? = null
) {
    val accent = collection.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    ClyroCard(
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
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = "Pinned collection",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (collection.favorite) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = "Favorite collection",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
