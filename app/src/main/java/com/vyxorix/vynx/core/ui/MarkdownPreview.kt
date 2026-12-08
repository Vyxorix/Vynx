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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.vyxorix.vynx.core.designsystem.LocalVynxLinkColor

/**
 * Lightweight offline Markdown renderer for notes and previews.
 */
@Composable
fun VynxMarkdownPreview(
    markdown: String,
    modifier: Modifier = Modifier
) {
    if (markdown.isBlank()) {
        Text(
            text = "Nothing to preview yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lines = markdown.lines()
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val linkColor = LocalVynxLinkColor.current
    val quoteBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    val onLinkClick: (String) -> Unit = { url -> openUrlInBrowser(context, url) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            val trimmed = line.trim()

            when {
                trimmed.startsWith("```") -> {
                    val codeLines = mutableListOf<String>()
                    index++
                    while (index < lines.size && !lines[index].trim().startsWith("```")) {
                        codeLines.add(lines[index])
                        index++
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = codeLines.joinToString("\n"),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                trimmed.startsWith("### ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("### "), codeBg, linkColor, onLinkClick),
                        style = MaterialTheme.typography.titleMedium,
                        color = primaryColor
                    )
                }
                trimmed.startsWith("## ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("## "), codeBg, linkColor, onLinkClick),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                trimmed.startsWith("# ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("# "), codeBg, linkColor, onLinkClick),
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                trimmed.startsWith("> ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("> "), codeBg, linkColor, onLinkClick),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawLine(
                                    color = quoteBarColor,
                                    start = Offset(0f, 0f),
                                    end = Offset(0f, size.height),
                                    strokeWidth = 3.dp.toPx()
                                )
                            }
                            .padding(start = 12.dp)
                    )
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge,
                            color = primaryColor
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = parseInlineMarkdown(trimmed.drop(2), codeBg, linkColor, onLinkClick),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                trimmed.isNotEmpty() -> {
                    Text(
                        text = parseInlineMarkdown(line, codeBg, linkColor, onLinkClick),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            index++
        }
    }
}

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBackground: Color,
    linkColor: Color,
    onLinkClick: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    val plainBuffer = StringBuilder()
    fun flushPlain() {
        if (plainBuffer.isNotEmpty()) {
            appendLinkedText(
                text = plainBuffer.toString(),
                linkColor = linkColor,
                onLinkClick = onLinkClick
            )
            plainBuffer.setLength(0)
        }
    }

    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("[", i) -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = text.substring(i + 1, closeBracket)
                        val rawUrl = text.substring(closeBracket + 2, closeParen).trim()
                        val normalized = normalizeWebUrl(rawUrl)
                        if (normalized != null) {
                            flushPlain()
                            val startOffset = length
                            append(label)
                            addLink(
                                url = LinkAnnotation.Url(
                                    url = normalized,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.Underline
                                        )
                                    ),
                                    linkInteractionListener = LinkInteractionListener { annotation ->
                                        val target = (annotation as? LinkAnnotation.Url)?.url ?: normalized
                                        onLinkClick(target)
                                    }
                                ),
                                start = startOffset,
                                end = startOffset + label.length
                            )
                            i = closeParen + 1
                            continue
                        }
                    }
                }
                plainBuffer.append(text[i])
                i++
            }
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    flushPlain()
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendLinkedText(
                        text = text.substring(i + 2, end),
                        linkColor = linkColor,
                        onLinkClick = onLinkClick
                    )
                    pop()
                    i = end + 2
                } else {
                    plainBuffer.append(text[i])
                    i++
                }
            }
            text.startsWith("`", i) -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    flushPlain()
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = inlineCodeBackground
                        )
                    )
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else {
                    plainBuffer.append(text[i])
                    i++
                }
            }
            text.startsWith("*", i) -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1) {
                    flushPlain()
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendLinkedText(
                        text = text.substring(i + 1, end),
                        linkColor = linkColor,
                        onLinkClick = onLinkClick
                    )
                    pop()
                    i = end + 1
                } else {
                    plainBuffer.append(text[i])
                    i++
                }
            }
            else -> {
                plainBuffer.append(text[i])
                i++
            }
        }
    }
    flushPlain()
}
