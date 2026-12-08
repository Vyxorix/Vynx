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
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface VynxAttachmentSource {
    val fileName: String
    val mimeType: String
    val sizeBytes: Long

    data class LocalFile(
        val file: File,
        override val fileName: String,
        override val mimeType: String,
        override val sizeBytes: Long
    ) : VynxAttachmentSource

    data class InMemoryBytes(
        val bytes: ByteArray,
        override val fileName: String,
        override val mimeType: String,
        override val sizeBytes: Long
    ) : VynxAttachmentSource
}

private enum class ViewerKind {
    IMAGE,
    PDF,
    MARKDOWN,
    TEXT,
    UNSUPPORTED
}

private const val MAX_IMAGE_DIMENSION_PX = 2048
private const val MAX_TEXT_PREVIEW_CHARS = 250_000
private const val MAX_PDF_PAGES_PREVIEW = 50
private const val MAX_PDF_RENDER_WIDTH_PX = 1280

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")
private val MARKDOWN_EXTENSIONS = setOf("md", "markdown")
private val TEXT_EXTENSIONS = setOf(
    "txt", "json", "xml", "yaml", "yml", "csv", "tsv", "log",
    "kt", "kts", "java", "py", "js", "ts", "jsx", "tsx",
    "html", "htm", "css", "sh", "bash", "sql", "toml", "properties", "ini", "conf", "gradle"
)

/**
 * Full-screen in-app viewer for images, PDFs, Markdown, text/code documents, and fallback file info.
 */
@Composable
fun VynxAttachmentViewerDialog(
    source: VynxAttachmentSource,
    onClose: () -> Unit,
    onOpenExternally: (() -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val kind = remember(source.fileName, source.mimeType) {
        classifyViewerKind(source.fileName, source.mimeType)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val activityWindow = context.findHostActivity()?.window
        SideEffect {
            if (dialogWindow != null && activityWindow != null) {
                val isSecure = (activityWindow.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
                if (isSecure) {
                    dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }

        when (kind) {
            ViewerKind.IMAGE -> FullscreenImageViewer(
                source = source,
                onClose = onClose,
                onOpenExternally = onOpenExternally
            )
            ViewerKind.PDF -> PdfDocumentViewer(
                source = source,
                onClose = onClose,
                onOpenExternally = onOpenExternally
            )
            ViewerKind.MARKDOWN, ViewerKind.TEXT -> TextDocumentViewer(
                source = source,
                isMarkdown = kind == ViewerKind.MARKDOWN,
                onClose = onClose,
                onCopyText = { text ->
                    if (AndroidClipboardHelper.copyText(context, source.fileName, text)) {
                        onShowMessage?.invoke("Copied document text to clipboard")
                    }
                },
                onOpenExternally = onOpenExternally
            )
            ViewerKind.UNSUPPORTED -> UnsupportedDocumentViewer(
                source = source,
                onClose = onClose,
                onOpenExternally = onOpenExternally
            )
        }
    }
}

@Composable
private fun FullscreenImageViewer(
    source: VynxAttachmentSource,
    onClose: () -> Unit,
    onOpenExternally: (() -> Unit)?
) {
    val context = LocalContext.current
    var scale by remember(source) { mutableFloatStateOf(1f) }
    var offsetX by remember(source) { mutableFloatStateOf(0f) }
    var offsetY by remember(source) { mutableFloatStateOf(0f) }

    val bitmapState by produceState<Pair<Boolean, Bitmap?>>(
        initialValue = true to null,
        key1 = source
    ) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeAttachmentBitmap(context, source, MAX_IMAGE_DIMENSION_PX) }.getOrNull()
        }
        value = false to decoded
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0F))
            .clipToBounds()
    ) {
        val (isLoading, bitmap) = bitmapState
        when {
            isLoading -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            bitmap != null -> {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = source.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(source) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(source) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                if (nextScale <= 1.02f) {
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    val maxOffsetX = (size.width * (nextScale - 1f)) * 0.5f
                                    val maxOffsetY = (size.height * (nextScale - 1f)) * 0.5f
                                    offsetX = (offsetX + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
                                    offsetY = (offsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to decode image preview.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (onOpenExternally != null) {
                        Button(onClick = onOpenExternally) {
                            Icon(imageVector = VynxIcons.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open in another app")
                        }
                    }
                }
            }
        }

        // Top-left back button always visible over full-screen picture
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0x990B0B0F)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0x990B0B0F),
                modifier = Modifier.padding(start = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = source.fileName,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onOpenExternally != null) {
                        IconButton(
                            onClick = onOpenExternally,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = VynxIcons.OpenInNew,
                                contentDescription = "Open with another app",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfDocumentViewer(
    source: VynxAttachmentSource,
    onClose: () -> Unit,
    onOpenExternally: (() -> Unit)?
) {
    val context = LocalContext.current
    val pdfMutex = remember(source) { Mutex() }

    val openPdfState = remember(source) { mutableStateOf<PdfSession?>(null) }
    val loadErrorState = remember(source) { mutableStateOf<String?>(null) }

    DisposableEffect(source) {
        var session: PdfSession? = null
        runCatching {
            val pfd = openPdfDescriptor(context, source)
            val renderer = PdfRenderer(pfd)
            session = PdfSession(descriptor = pfd, renderer = renderer)
        }.onSuccess {
            openPdfState.value = session
            loadErrorState.value = null
        }.onFailure { err ->
            loadErrorState.value = err.message ?: "Unable to open PDF document."
        }
        onDispose {
            runCatching { session?.renderer?.close() }
            runCatching { session?.descriptor?.close() }
        }
    }

    val pdfSession = openPdfState.value
    val totalPages = pdfSession?.renderer?.pageCount ?: 0
    val renderedPageCount = totalPages.coerceAtMost(MAX_PDF_PAGES_PREVIEW)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DocumentTopBar(
                title = source.fileName,
                subtitle = if (totalPages > 0) {
                    "$totalPages page${if (totalPages == 1) "" else "s"} · ${formatFileSize(source.sizeBytes)}"
                } else {
                    "PDF · ${formatFileSize(source.sizeBytes)}"
                },
                onClose = onClose,
                onOpenExternally = onOpenExternally
            )
        }
    ) { innerPadding ->
        val errorMsg = loadErrorState.value
        when {
            errorMsg != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = errorMsg, style = MaterialTheme.typography.bodyMedium)
                        if (onOpenExternally != null) {
                            Button(onClick = onOpenExternally) {
                                Icon(imageVector = VynxIcons.OpenInNew, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open in another app")
                            }
                        }
                    }
                }
            }
            pdfSession == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            renderedPageCount == 0 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("This PDF has no pages.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(count = renderedPageCount, key = { it }) { pageIndex ->
                        PdfPageCard(
                            renderer = pdfSession.renderer,
                            pdfMutex = pdfMutex,
                            pageIndex = pageIndex,
                            totalPages = totalPages
                        )
                    }
                    if (totalPages > MAX_PDF_PAGES_PREVIEW) {
                        item(key = "pdf_truncated_notice") {
                            Text(
                                text = "Showing first $MAX_PDF_PAGES_PREVIEW of $totalPages pages.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    renderer: PdfRenderer,
    pdfMutex: Mutex,
    pageIndex: Int,
    totalPages: Int
) {
    val pageBitmap by produceState<Bitmap?>(initialValue = null, renderer, pageIndex) {
        value = withContext(Dispatchers.IO) {
            pdfMutex.withLock {
                runCatching {
                    val page = renderer.openPage(pageIndex)
                    try {
                        val targetWidth = MAX_PDF_RENDER_WIDTH_PX.coerceAtLeast(page.width)
                        val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetWidth)
                            .toInt()
                            .coerceAtLeast(1)
                        Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).apply {
                            eraseColor(AndroidColor.WHITE)
                            page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    } finally {
                        page.close()
                    }
                }.getOrNull()
            }
        }
    }

    VynxCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val bmp = pageBitmap
            if (bmp != null) {
                val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1} of $totalPages",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            Text(
                text = "Page ${pageIndex + 1} / $totalPages",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun TextDocumentViewer(
    source: VynxAttachmentSource,
    isMarkdown: Boolean,
    onClose: () -> Unit,
    onCopyText: (String) -> Unit,
    onOpenExternally: (() -> Unit)?
) {
    var rawMode by remember(source) { mutableStateOf(!isMarkdown) }

    val textState by produceState<Pair<Boolean, String?>>(
        initialValue = true to null,
        key1 = source
    ) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { readUtf8Preview(source) }.getOrNull()
        }
        value = false to loaded
    }

    val (isLoading, decodedText) = textState

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DocumentTopBar(
                title = source.fileName,
                subtitle = "${source.mimeType} · ${formatFileSize(source.sizeBytes)}",
                onClose = onClose,
                extraActions = {
                    if (isMarkdown && decodedText != null) {
                        IconButton(onClick = { rawMode = !rawMode }) {
                            Icon(
                                imageVector = if (rawMode) VynxIcons.Visibility else Icons.Outlined.Edit,
                                contentDescription = if (rawMode) "Rendered preview" else "Raw text"
                            )
                        }
                    }
                    if (!decodedText.isNullOrEmpty()) {
                        IconButton(onClick = { onCopyText(decodedText) }) {
                            Icon(
                                imageVector = VynxIcons.ContentCopy,
                                contentDescription = "Copy text"
                            )
                        }
                    }
                },
                onOpenExternally = onOpenExternally
            )
        }
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            decodedText != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    if (isMarkdown && !rawMode) {
                        VynxMarkdownPreview(
                            markdown = decodedText,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        SelectionContainer {
                            VynxLinkedText(
                                text = decodedText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Unable to read text content.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun UnsupportedDocumentViewer(
    source: VynxAttachmentSource,
    onClose: () -> Unit,
    onOpenExternally: (() -> Unit)?
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DocumentTopBar(
                title = source.fileName,
                subtitle = "${source.mimeType} · ${formatFileSize(source.sizeBytes)}",
                onClose = onClose,
                onOpenExternally = onOpenExternally
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            VynxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = VynxIcons.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = source.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${source.mimeType} · ${formatFileSize(source.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "In-app preview isn't supported for this binary file format.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onOpenExternally != null) {
                        Button(
                            onClick = onOpenExternally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = VynxIcons.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open with another app")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentTopBar(
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    onOpenExternally: (() -> Unit)?,
    extraActions: @Composable () -> Unit = {}
) {
    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back"
                    )
                }
            },
            title = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = {
                extraActions()
                if (onOpenExternally != null) {
                    IconButton(onClick = onOpenExternally) {
                        Icon(
                            imageVector = VynxIcons.OpenInNew,
                            contentDescription = "Open with another app"
                        )
                    }
                }
            }
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    }
}

private data class PdfSession(
    val descriptor: ParcelFileDescriptor,
    val renderer: PdfRenderer
)

private fun classifyViewerKind(fileName: String, mimeType: String): ViewerKind {
    val mime = mimeType.lowercase().substringBefore(';').trim()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> ViewerKind.IMAGE
        mime == "application/pdf" || ext == "pdf" -> ViewerKind.PDF
        mime == "text/markdown" || mime == "text/x-markdown" || ext in MARKDOWN_EXTENSIONS -> ViewerKind.MARKDOWN
        mime.startsWith("text/") ||
            mime == "application/json" ||
            mime == "application/xml" ||
            mime == "application/javascript" ||
            mime == "application/x-yaml" ||
            ext in TEXT_EXTENSIONS -> ViewerKind.TEXT
        else -> ViewerKind.UNSUPPORTED
    }
}

private fun decodeAttachmentBitmap(
    context: Context,
    source: VynxAttachmentSource,
    maxDimensionPx: Int
): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val imageSource = when (source) {
            is VynxAttachmentSource.LocalFile -> ImageDecoder.createSource(source.file)
            is VynxAttachmentSource.InMemoryBytes -> ImageDecoder.createSource(ByteBuffer.wrap(source.bytes))
        }
        return ImageDecoder.decodeBitmap(imageSource) { decoder, info, _ ->
            val srcW = info.size.width
            val srcH = info.size.height
            if (srcW > maxDimensionPx || srcH > maxDimensionPx) {
                val ratio = minOf(maxDimensionPx.toFloat() / srcW, maxDimensionPx.toFloat() / srcH)
                decoder.setTargetSize(
                    (srcW * ratio).toInt().coerceAtLeast(1),
                    (srcH * ratio).toInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    when (source) {
        is VynxAttachmentSource.LocalFile -> BitmapFactory.decodeFile(source.file.absolutePath, boundsOpts)
        is VynxAttachmentSource.InMemoryBytes -> BitmapFactory.decodeByteArray(source.bytes, 0, source.bytes.size, boundsOpts)
    }
    var sampleSize = 1
    var width = boundsOpts.outWidth
    var height = boundsOpts.outHeight
    while (width > maxDimensionPx || height > maxDimensionPx) {
        sampleSize *= 2
        width /= 2
        height /= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return when (source) {
        is VynxAttachmentSource.LocalFile -> BitmapFactory.decodeFile(source.file.absolutePath, decodeOpts)
        is VynxAttachmentSource.InMemoryBytes -> BitmapFactory.decodeByteArray(source.bytes, 0, source.bytes.size, decodeOpts)
    }
}

private fun openPdfDescriptor(
    context: Context,
    source: VynxAttachmentSource
): ParcelFileDescriptor = when (source) {
    is VynxAttachmentSource.LocalFile -> ParcelFileDescriptor.open(source.file, ParcelFileDescriptor.MODE_READ_ONLY)
    is VynxAttachmentSource.InMemoryBytes -> {
        val tempFile = File.createTempFile("vynx_pdf_", ".pdf", context.cacheDir)
        try {
            tempFile.writeBytes(source.bytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            // Unlink directory entry immediately; open descriptor stays valid until closed
            runCatching { tempFile.delete() }
        }
    }
}

private fun readUtf8Preview(source: VynxAttachmentSource): String {
    val raw = when (source) {
        is VynxAttachmentSource.LocalFile -> source.file.readText(Charsets.UTF_8)
        is VynxAttachmentSource.InMemoryBytes -> source.bytes.toString(Charsets.UTF_8)
    }
    return if (raw.length > MAX_TEXT_PREVIEW_CHARS) {
        raw.take(MAX_TEXT_PREVIEW_CHARS) + "\n\n… (truncated for preview)"
    } else {
        raw
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
