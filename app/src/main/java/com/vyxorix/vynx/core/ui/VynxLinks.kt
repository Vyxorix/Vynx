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

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyxorix.vynx.core.designsystem.LocalVynxLinkColor

data class DetectedLink(
    val start: Int,
    val end: Int,
    val displayText: String,
    val url: String
)

private val URL_CANDIDATE_REGEX = Regex(
    """(?i)\b(?:https?://[^\s<>"'`]+|www\.[a-z0-9-]+(?:\.[a-z0-9-]+)+(?::\d{1,5})?(?:[/?#][^\s<>"'`]*)?|(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,24}(?::\d{1,5})?(?:[/?#][^\s<>"'`]*)?)"""
)

private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', '\'', '"', '\u00AB', '\u00BB', '\u2039', '\u203A', '\u201D', '\u2019')

private val STRONG_WEB_TLDS = setOf(
    "com", "org", "net", "edu", "gov", "mil", "int",
    "io", "dev", "app", "ai", "gg", "xyz", "info", "biz",
    "tech", "site", "online", "store", "blog", "cloud", "club", "space",
    "wiki", "news", "live", "page", "link", "design", "studio", "tools",
    "codes", "run", "build", "shop", "click", "top", "one", "fun", "life",
    "work", "world", "today", "zone", "network", "systems", "digital",
    "media", "agency", "group", "team", "center", "social", "chat",
    "forum", "docs", "host", "email", "pro", "asia", "eu",
    "uk", "us", "ca", "de", "fr", "jp", "au", "ru", "cn", "kr", "tw",
    "sg", "nz", "ie", "br", "es", "nl", "se", "ch", "gov"
)

private val PATH_REQUIRED_WEB_TLDS = setOf(
    "co", "me", "tv", "cc", "so", "to", "be", "ly", "fm",
    "in", "it", "id", "pl", "tr", "mx", "ar", "za"
)

/**
 * Normalizes a web link string into a safe `http://` or `https://` URL, or returns null
 * if the scheme/host is invalid or unsupported.
 */
fun normalizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    val withScheme = when {
        trimmed.startsWith("https://", ignoreCase = true) ->
            "https://" + trimmed.substring(8)
        trimmed.startsWith("http://", ignoreCase = true) ->
            "http://" + trimmed.substring(7)
        trimmed.contains("://") -> return null
        trimmed.startsWith("javascript:", ignoreCase = true) ||
            trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("file:", ignoreCase = true) ||
            trimmed.startsWith("mailto:", ignoreCase = true) ||
            trimmed.startsWith("tel:", ignoreCase = true) -> return null
        else -> "https://$trimmed"
    }

    val authorityStart = withScheme.indexOf("://") + 3
    if (authorityStart >= withScheme.length) return null

    val authorityEnd = withScheme.indexOfAny(charArrayOf('/', '?', '#'), startIndex = authorityStart)
        .let { if (it == -1) withScheme.length else it }
    val authority = withScheme.substring(authorityStart, authorityEnd)
    if (authority.isBlank() || authority.contains('@')) return null

    val host = authority.substringBefore(':').lowercase()
    if (host.isEmpty() || host.startsWith('.') || host.endsWith('.') || host.contains("..")) {
        return null
    }

    if (host != "localhost" && !host.contains('.')) {
        return null
    }

    val portPart = authority.substringAfter(':', missingDelimiterValue = "")
    if (portPart.isNotEmpty()) {
        val port = portPart.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
    }

    return withScheme
}

/**
 * Finds clickable HTTP(S), `www.`, and bare domain web links within [text],
 * avoiding false positives on email domains, filenames, and balanced URL parentheses.
 */
fun findDetectedLinks(text: String): List<DetectedLink> {
    if (text.isBlank()) return emptyList()

    val results = mutableListOf<DetectedLink>()
    for (match in URL_CANDIDATE_REGEX.findAll(text)) {
        val start = match.range.first
        if (start > 0) {
            val prev = text[start - 1]
            if (prev == '@' || prev == '_' || prev == '.' || prev == '/' || prev == '-' || prev == ':' || prev.isLetterOrDigit()) {
                continue
            }
        }

        val cleaned = trimTrailingPunctuation(match.value)
        if (cleaned.isEmpty()) continue

        val hasExplicitScheme = cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        val hasWwwPrefix = cleaned.startsWith("www.", ignoreCase = true)

        val normalized = normalizeWebUrl(cleaned) ?: continue
        if (!hasExplicitScheme && !hasWwwPrefix && !isPlausibleBareDomainUrl(cleaned)) {
            continue
        }

        results.add(
            DetectedLink(
                start = start,
                end = start + cleaned.length,
                displayText = cleaned,
                url = normalized
            )
        )
    }
    return results
}

private fun trimTrailingPunctuation(raw: String): String {
    var end = raw.length
    while (end > 0) {
        val ch = raw[end - 1]
        if (ch in TRAILING_PUNCTUATION) {
            end--
            continue
        }
        if (ch == ')' || ch == ']' || ch == '}') {
            val openChar = when (ch) {
                ')' -> '('
                ']' -> '['
                else -> '{'
            }
            val slice = raw.substring(0, end)
            val openCount = slice.count { it == openChar }
            val closeCount = slice.count { it == ch }
            if (closeCount > openCount) {
                end--
                continue
            }
        }
        break
    }
    return raw.substring(0, end)
}

private fun isPlausibleBareDomainUrl(raw: String): Boolean {
    val slashIndex = raw.indexOf('/')
    val queryIndex = raw.indexOf('?')
    val hashIndex = raw.indexOf('#')
    val authorityEnd = listOf(slashIndex, queryIndex, hashIndex)
        .filter { it != -1 }
        .minOrNull() ?: raw.length

    val authority = raw.substring(0, authorityEnd)
    val host = authority.substringBefore(':').lowercase()
    val labels = host.split('.')
    if (labels.size < 2) return false
    if (labels.any { it.isEmpty() || it.startsWith('-') || it.endsWith('-') }) return false

    val tld = labels.last()
    if (tld in STRONG_WEB_TLDS) return true
    if (tld in PATH_REQUIRED_WEB_TLDS) {
        return slashIndex != -1 && raw.length > slashIndex + 1
    }
    return false
}

/**
 * Opens [rawUrl] in the device's default browser using [Intent.ACTION_VIEW].
 */
fun openUrlInBrowser(context: Context, rawUrl: String): Boolean {
    val normalized = normalizeWebUrl(rawUrl) ?: return false
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        Toast.makeText(context, "No compatible browser app found", Toast.LENGTH_SHORT).show()
        false
    }
}

/**
 * Appends [text] to [AnnotatedString.Builder], styling any detected links in [linkColor] with underline
 * and optionally attaching clickable [LinkAnnotation.Url] handlers.
 */
fun AnnotatedString.Builder.appendLinkedText(
    text: String,
    linkColor: Color,
    onLinkClick: ((String) -> Unit)?
) {
    val baseOffset = length
    append(text)
    val links = findDetectedLinks(text)
    val linkStyle = SpanStyle(
        color = linkColor,
        textDecoration = TextDecoration.Underline
    )
    links.forEach { link ->
        val absStart = baseOffset + link.start
        val absEnd = baseOffset + link.end
        if (onLinkClick != null) {
            addLink(
                url = LinkAnnotation.Url(
                    url = link.url,
                    styles = TextLinkStyles(style = linkStyle),
                    linkInteractionListener = LinkInteractionListener { annotation ->
                        val target = (annotation as? LinkAnnotation.Url)?.url ?: link.url
                        onLinkClick(target)
                    }
                ),
                start = absStart,
                end = absEnd
            )
        } else {
            addStyle(linkStyle, absStart, absEnd)
        }
    }
}

/**
 * Builds an [AnnotatedString] with detected links styled in blue + underline and optional click handler.
 */
fun buildLinkedAnnotatedString(
    text: String,
    linkColor: Color,
    onLinkClick: ((String) -> Unit)?
): AnnotatedString = buildAnnotatedString {
    appendLinkedText(text = text, linkColor = linkColor, onLinkClick = onLinkClick)
}

/**
 * Highlights detected URLs inside Compose text fields in link blue + underline without altering offsets.
 */
class VynxLinkVisualTransformation(
    private val linkColor: Color
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = buildLinkedAnnotatedString(
            text = text.text,
            linkColor = linkColor,
            onLinkClick = null
        )
        return TransformedText(styled, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VynxLinkVisualTransformation) return false
        return linkColor == other.linkColor
    }

    override fun hashCode(): Int = linkColor.hashCode()
}

@Composable
fun rememberLinkVisualTransformation(): VisualTransformation {
    val linkColor = LocalVynxLinkColor.current
    return remember(linkColor) { VynxLinkVisualTransformation(linkColor) }
}

@Composable
fun rememberLinkedText(text: String): AnnotatedString {
    val context = LocalContext.current
    val linkColor = LocalVynxLinkColor.current
    return remember(text, linkColor, context) {
        buildLinkedAnnotatedString(
            text = text,
            linkColor = linkColor,
            onLinkClick = { url -> openUrlInBrowser(context, url) }
        )
    }
}

/**
 * Displays [text] with any embedded links rendered in blue + underline and opening in the default browser on tap.
 */
@Composable
fun VynxLinkedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val linkedText = rememberLinkedText(text)
    Text(
        text = linkedText,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow
    )
}

/**
 * Compact action bar displayed in text editors when the cursor lands on a detected link.
 */
@Composable
fun DetectedLinkActionBar(
    link: DetectedLink,
    onOpenClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCopyClick: (() -> Unit)? = null
) {
    val linkColor = LocalVynxLinkColor.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = linkColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, linkColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenClick)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = VynxIcons.Link,
                    contentDescription = null,
                    tint = linkColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = link.displayText,
                    color = linkColor,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = TextDecoration.Underline
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onCopyClick != null) {
                    IconButton(
                        onClick = onCopyClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = VynxIcons.ContentCopy,
                            contentDescription = "Copy link",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Open",
                        color = linkColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = VynxIcons.OpenInNew,
                        contentDescription = "Open link in browser",
                        tint = linkColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
