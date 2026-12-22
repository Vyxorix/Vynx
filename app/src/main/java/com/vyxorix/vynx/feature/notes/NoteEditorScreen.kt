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

package com.vyxorix.vynx.feature.notes

import com.vyxorix.vynx.core.ui.VynxIcons
import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.DetectedLinkActionBar
import com.vyxorix.vynx.core.ui.VynxAttachmentSource
import com.vyxorix.vynx.core.ui.VynxAttachmentViewerDialog
import com.vyxorix.vynx.core.ui.VynxConfirmationDialog
import com.vyxorix.vynx.core.ui.VynxLinkedText
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxMarkdownPreview
import com.vyxorix.vynx.core.ui.findDetectedLinks
import com.vyxorix.vynx.core.ui.findHostActivity
import com.vyxorix.vynx.core.ui.openUrlInBrowser
import com.vyxorix.vynx.core.ui.rememberLinkVisualTransformation
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.WorkspaceAttachment
import com.vyxorix.vynx.feature.clipboard.CollectionPickerDialog
import com.vyxorix.vynx.feature.clipboard.CreateCollectionDialog
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.vynx.platform.files.SafUriReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PICKER_LOG_TAG = "VynxNoteAttachment"

private val SUPPORTED_CODE_LANGUAGES = listOf(
    "Kotlin", "Python", "JavaScript", "TypeScript", "SQL", "JSON", "Bash", "HTML/CSS", "Other"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    viewModel: NoteEditorViewModel,
    onNavigateBack: () -> Unit,
    onBeforeExternalPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var showCollectionPicker by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var previewingAttachment by remember { mutableStateOf<WorkspaceAttachment?>(null) }
    var tagDraft by remember { mutableStateOf("") }
    var zenMode by remember { mutableStateOf(false) }
    var toolbarVisible by remember { mutableStateOf(true) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(zenMode) {
            val window = view.context.findHostActivity()?.window
            val controller = window?.let { WindowInsetsControllerCompat(it, view) }
            if (window != null && controller != null) {
                if (zenMode) {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
            onDispose {
                if (zenMode && controller != null) {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
        }
    }

    BackHandler(enabled = zenMode) {
        zenMode = false
    }

    val committedTags = remember(state.tagsInput) {
        state.tagsInput
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val appendTagTokens: (String) -> Unit = { raw ->
        val parts = raw
            .split(',', ' ', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isNotEmpty()) {
            val updated = (committedTags + parts).distinct()
            viewModel.updateTagsInput(updated.joinToString(", "))
        }
        tagDraft = ""
    }

    val handlePickedUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        SafUriReader.readBounded(context, uri)
                    }
                }.onSuccess { payload ->
                    viewModel.attachFile(payload.fileName, payload.mimeType, payload.bytes)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Unable to attach file.")
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedUri
    )

    val launchAttachmentPicker: () -> Unit = {
        onBeforeExternalPicker()
        try {
            openDocumentLauncher.launch(arrayOf("*/*"))
        } catch (error: Exception) {
            Log.e(
                PICKER_LOG_TAG,
                "OpenDocument picker launch failed (${error::class.java.name}): ${error.message}",
                error
            )
            val userMessage = when (error) {
                is ActivityNotFoundException -> "No compatible file picker app is available on this device."
                else -> "Unable to open the file picker."
            }
            scope.launch {
                snackbarHostState.showSnackbar(userMessage)
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (tagDraft.isNotBlank()) appendTagTokens(tagDraft)
        viewModel.flushAutosave()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushAutosave()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NoteEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                NoteEditorEvent.DeletedAndExit -> onNavigateBack()
            }
        }
    }

    AnimatedContent(
        targetState = zenMode && !state.isLoading,
        transitionSpec = {
            fadeIn(tween(250)) togetherWith fadeOut(tween(250))
        },
        modifier = modifier.fillMaxSize(),
        label = "NoteEditorZenTransition"
    ) { isZen ->
        if (isZen) {
            ZenModeScreen(
                content = state.content,
                onContentChange = viewModel::updateContent,
                isCodeFormat = state.contentFormat == NoteFormat.CODE,
                codeLanguage = state.languageLabel,
                toolbarVisible = toolbarVisible,
                onShowToolbar = { toolbarVisible = true },
                onHideToolbar = { toolbarVisible = false },
                onExitZen = { zenMode = false }
            )
        } else {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .imePadding()
                    )
                },
                topBar = {
                    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                        val topBarTitle = state.title.trim().ifEmpty { "New note" }
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = {
                                        if (tagDraft.isNotBlank()) appendTagTokens(tagDraft)
                                        viewModel.flushAutosave()
                                        onNavigateBack()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Save and go back"
                                    )
                                }
                            },
                            title = {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = topBarTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (state.content.isNotEmpty() || state.autosaveStatus.label.isNotEmpty()) {
                                        val statusTextColor = if (state.autosaveStatus == AutosaveStatus.ERROR) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                        val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        val subtitle = buildAnnotatedString {
                                            if (state.content.isNotEmpty()) {
                                                withStyle(SpanStyle(color = mutedColor)) {
                                                    append("${state.content.length} chars")
                                                }
                                            }
                                            if (state.autosaveStatus.label.isNotEmpty()) {
                                                if (state.content.isNotEmpty()) {
                                                    withStyle(SpanStyle(color = mutedColor)) {
                                                        append(" · ")
                                                    }
                                                }
                                                withStyle(SpanStyle(color = statusTextColor)) {
                                                    append(state.autosaveStatus.label)
                                                }
                                            }
                                        }
                                        Text(
                                            text = subtitle,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (state.contentFormat != NoteFormat.CODE) {
                                    IconButton(
                                        onClick = viewModel::togglePreview,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (state.isPreviewMode) {
                                                Icons.Outlined.Edit
                                            } else {
                                                VynxIcons.Visibility
                                            },
                                            contentDescription = if (state.isPreviewMode) {
                                                "Edit mode"
                                            } else if (state.contentFormat == NoteFormat.MARKDOWN) {
                                                "Preview Markdown"
                                            } else {
                                                "Reader mode"
                                            }
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::togglePinned,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = VynxIcons.PushPin,
                                        contentDescription = if (state.pinned) "Unpin" else "Pin",
                                        tint = if (state.pinned) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::toggleFavorite,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.favorite) {
                                            Icons.Outlined.Favorite
                                        } else {
                                            Icons.Outlined.FavoriteBorder
                                        },
                                        contentDescription = if (state.favorite) "Unfavorite" else "Favorite",
                                        tint = if (state.favorite) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "More options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = VynxIcons.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            text = { Text("Copy") },
                                            enabled = state.content.isNotBlank(),
                                            onClick = {
                                                showOverflowMenu = false
                                                if (state.content.isNotBlank() &&
                                                    AndroidClipboardHelper.copyText(context, state.title, state.content)
                                                ) {
                                                    scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Share,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            text = { Text("Share") },
                                            enabled = state.content.isNotBlank(),
                                            onClick = {
                                                showOverflowMenu = false
                                                if (state.content.isNotBlank()) {
                                                    AndroidClipboardHelper.shareText(context, state.title, state.content)
                                                }
                                            }
                                        )
                                        if (state.itemId != null) {
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = VynxIcons.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                text = {
                                                    Text(
                                                        text = "Move to Trash",
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showDeleteDialog = true
                                                }
                                            )
                                        }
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
            ) { innerPadding ->
                if (state.isLoading) {
                    VynxLoadingState(
                        label = "Loading note…",
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(innerPadding)
                    )
                } else {
                    val immersiveFieldColors = immersiveNoteFieldColors()
                    val isCodeFormat = state.contentFormat == NoteFormat.CODE
                    val bodyTextStyle = noteBodyTextStyle(isCodeFormat)
                    val bodyPlaceholder = noteBodyPlaceholder(isCodeFormat, state.languageLabel)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(top = innerPadding.calculateTopPadding())
                    ) {
                        // ContentTypeSelector (fixed height, scrollable row)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NoteFormat.entries.forEach { format ->
                                NoteSelectorChip(
                                    label = format.label,
                                    selected = state.contentFormat == format,
                                    onClick = { viewModel.selectFormat(format) }
                                )
                            }
                        }

                        // Language selector for Code Snippets
                        if (state.contentFormat == NoteFormat.CODE) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SUPPORTED_CODE_LANGUAGES.forEach { lang ->
                                    NoteSelectorChip(
                                        label = lang,
                                        selected = state.languageLabel == lang,
                                        onClick = { viewModel.updateLanguage(lang) }
                                    )
                                }
                            }
                        }

                        // TitleTextField (transparent, immersive, single line)
                        TextField(
                            value = state.title,
                            onValueChange = viewModel::updateTitle,
                            placeholder = {
                                Text(
                                    text = "Title",
                                    style = TextStyle(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.1.sp
                                    )
                                )
                            },
                            textStyle = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.1.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            singleLine = true,
                            colors = immersiveFieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )

                        // NoteBody area + Zen Mode trigger button
                        val linkVisualTransformation = rememberLinkVisualTransformation()
                        var bodyFieldValue by remember(state.itemId) {
                            mutableStateOf(TextFieldValue(state.content))
                        }
                        LaunchedEffect(state.content) {
                            if (bodyFieldValue.text != state.content) {
                                val clampedStart = bodyFieldValue.selection.start.coerceIn(0, state.content.length)
                                val clampedEnd = bodyFieldValue.selection.end.coerceIn(0, state.content.length)
                                bodyFieldValue = bodyFieldValue.copy(
                                    text = state.content,
                                    selection = TextRange(clampedStart, clampedEnd)
                                )
                            }
                        }
                        val detectedLinks = remember(state.content) {
                            findDetectedLinks(state.content)
                        }
                        val activeCursorLink = remember(detectedLinks, bodyFieldValue.selection) {
                            val cursor = bodyFieldValue.selection.start
                            detectedLinks.firstOrNull { cursor in it.start..it.end }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (state.isPreviewMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    if (state.contentFormat == NoteFormat.MARKDOWN) {
                                        VynxMarkdownPreview(
                                            markdown = state.content,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        SelectionContainer {
                                            VynxLinkedText(
                                                text = state.content.ifBlank { "Nothing to view yet." },
                                                style = bodyTextStyle,
                                                color = if (state.content.isBlank()) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            } else {
                                TextField(
                                    value = bodyFieldValue,
                                    onValueChange = { nextValue ->
                                        bodyFieldValue = nextValue
                                        if (nextValue.text != state.content) {
                                            viewModel.updateContent(nextValue.text)
                                        }
                                    },
                                    placeholder = {
                                        Text(
                                            text = bodyPlaceholder,
                                            style = TextStyle(
                                                fontSize = 16.sp,
                                                lineHeight = 28.sp,
                                                letterSpacing = 0.2.sp
                                            )
                                        )
                                    },
                                    textStyle = bodyTextStyle,
                                    visualTransformation = linkVisualTransformation,
                                    minLines = 10,
                                    maxLines = Int.MAX_VALUE,
                                    colors = immersiveFieldColors,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                )

                                IconButton(
                                    onClick = {
                                        toolbarVisible = true
                                        zenMode = true
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp)
                                        .size(32.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                ) {
                                    Icon(
                                        imageVector = VynxIcons.Fullscreen,
                                        contentDescription = "Zen mode",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Compact BottomBar (tags chip input + collection row + optional attachments strip)
                        val selectedCollectionName = remember(state.collectionId, state.collections) {
                            state.collections.firstOrNull { it.id == state.collectionId }?.name ?: "Unassigned"
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .imePadding()
                            ) {
                                if (!state.isPreviewMode && activeCursorLink != null) {
                                    DetectedLinkActionBar(
                                        link = activeCursorLink,
                                        onOpenClick = { openUrlInBrowser(context, activeCursorLink.url) },
                                        onCopyClick = {
                                            if (AndroidClipboardHelper.copyText(context, "Link", activeCursorLink.url)) {
                                                scope.launch { snackbarHostState.showSnackbar("Link copied") }
                                            }
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                                TagChipInput(
                                    tags = committedTags,
                                    draft = tagDraft,
                                    onDraftChange = { next ->
                                        if (next.contains(',') || next.contains(' ') || next.contains('\n')) {
                                            appendTagTokens(next)
                                        } else {
                                            tagDraft = next
                                        }
                                    },
                                    onCommitDraft = { appendTagTokens(tagDraft) },
                                    onRemoveTag = { tag ->
                                        val updated = committedTags.filterNot { it == tag }
                                        viewModel.updateTagsInput(updated.joinToString(", "))
                                    }
                                )

                                // Collection row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssistChip(
                                        onClick = { showCollectionPicker = true },
                                        modifier = Modifier.weight(1f, fill = false),
                                        leadingIcon = {
                                            Icon(
                                                imageVector = VynxIcons.Folder,
                                                contentDescription = null,
                                                modifier = Modifier.size(AssistChipDefaults.IconSize)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = selectedCollectionName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = launchAttachmentPicker,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = VynxIcons.AttachFile,
                                                contentDescription = "Attach file",
                                                tint = if (state.attachments.isNotEmpty()) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        TextButton(
                                            onClick = { showCreateCollectionDialog = true },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.primary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("New collection")
                                        }
                                    }
                                }

                                // Compact attachments strip (visible only when files are attached)
                                if (state.attachments.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        state.attachments.forEach { attachment ->
                                            InputChip(
                                                selected = false,
                                                onClick = {
                                                    val file = viewModel.resolveAttachmentFile(attachment)
                                                    if (file != null && file.exists()) {
                                                        previewingAttachment = attachment
                                                    } else {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("Attachment file could not be found.")
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = VynxIcons.OpenInNew,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = attachment.originalFileName,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = "Remove ${attachment.originalFileName}",
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { viewModel.removeAttachment(attachment.id) }
                                                    )
                                                },
                                                modifier = Modifier.height(30.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        VynxConfirmationDialog(
            title = "Move to Trash?",
            message = "This item will be moved to Trash and can be restored anytime.",
            confirmLabel = "Move to Trash",
            onConfirm = {
                showDeleteDialog = false
                viewModel.moveToTrash()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showCollectionPicker) {
        CollectionPickerDialog(
            collections = state.collections,
            selectedCollectionId = state.collectionId,
            onSelectCollection = { collectionId ->
                viewModel.selectCollection(collectionId)
                showCollectionPicker = false
            },
            onCreateNew = {
                showCollectionPicker = false
                showCreateCollectionDialog = true
            },
            onDismiss = { showCollectionPicker = false }
        )
    }

    if (showCreateCollectionDialog) {
        CreateCollectionDialog(
            onCreate = { name ->
                viewModel.createCollection(name)
                showCreateCollectionDialog = false
            },
            onDismiss = { showCreateCollectionDialog = false }
        )
    }

    val currentPreview = previewingAttachment
    if (currentPreview != null) {
        val file = viewModel.resolveAttachmentFile(currentPreview)
        if (file != null && file.exists()) {
            VynxAttachmentViewerDialog(
                source = VynxAttachmentSource.LocalFile(
                    file = file,
                    fileName = currentPreview.originalFileName,
                    mimeType = currentPreview.mimeType,
                    sizeBytes = currentPreview.sizeBytes
                ),
                onClose = { previewingAttachment = null },
                onOpenExternally = {
                    runCatching {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, currentPreview.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(viewIntent, currentPreview.originalFileName)
                        )
                    }.onFailure {
                        scope.launch {
                            snackbarHostState.showSnackbar("No installed app can open ${currentPreview.mimeType}.")
                        }
                    }
                },
                onShowMessage = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        } else {
            previewingAttachment = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZenModeScreen(
    content: String,
    onContentChange: (String) -> Unit,
    isCodeFormat: Boolean,
    codeLanguage: String,
    toolbarVisible: Boolean,
    onShowToolbar: () -> Unit,
    onHideToolbar: () -> Unit,
    onExitZen: () -> Unit
) {
    var interactionNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(content, toolbarVisible, interactionNonce) {
        if (toolbarVisible) {
            delay(3_000L)
            onHideToolbar()
        }
    }

    val zenFieldColors = immersiveNoteFieldColors()
    val bodyTextStyle = noteBodyTextStyle(isCodeFormat)
    val bodyPlaceholder = noteBodyPlaceholder(isCodeFormat, codeLanguage)
    val linkVisualTransformation = rememberLinkVisualTransformation()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    interactionNonce++
                    onShowToolbar()
                }
            }
    ) {
        TextField(
            value = content,
            onValueChange = onContentChange,
            placeholder = {
                Text(
                    text = bodyPlaceholder,
                    style = TextStyle(
                        fontSize = 16.sp,
                        lineHeight = 28.sp,
                        letterSpacing = 0.2.sp
                    )
                )
            },
            textStyle = bodyTextStyle,
            visualTransformation = linkVisualTransformation,
            maxLines = Int.MAX_VALUE,
            colors = zenFieldColors,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 16.dp)
        )

        AnimatedVisibility(
            visible = toolbarVisible,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onExitZen) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Exit Zen mode",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (content.isNotEmpty()) {
                            Text(
                                text = "${content.length} chars",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChipInput(
    tags: List<String>,
    draft: String,
    onDraftChange: (String) -> Unit,
    onCommitDraft: () -> Unit,
    onRemoveTag: (String) -> Unit,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
) {
    val tagScrollState = rememberScrollState()
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 84.dp)
                .verticalScroll(tagScrollState, enabled = tagScrollState.maxValue > 0)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tags.forEach { tag ->
                InputChip(
                    selected = false,
                    onClick = { onRemoveTag(tag) },
                    modifier = Modifier.height(28.dp),
                    label = {
                        Text(
                            text = tag,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Remove tag",
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    colors = InputChipDefaults.inputChipColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        labelColor = MaterialTheme.colorScheme.primary,
                        trailingIconColor = MaterialTheme.colorScheme.primary
                    ),
                    border = InputChipDefaults.inputChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 28.dp)
                    .widthIn(min = 80.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "Add tag…",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onCommitDraft() }),
                    modifier = Modifier
                        .width(IntrinsicSize.Min)
                        .widthIn(min = 80.dp)
                        .onFocusChanged { focusState ->
                            if (!focusState.isFocused && draft.isNotBlank()) {
                                onCommitDraft()
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun immersiveNoteFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedTextColor = MaterialTheme.colorScheme.onBackground,
    unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
)

@Composable
private fun noteBodyTextStyle(isCodeFormat: Boolean): TextStyle = TextStyle(
    fontSize = 16.sp,
    lineHeight = 28.sp,
    letterSpacing = 0.2.sp,
    color = MaterialTheme.colorScheme.onBackground,
    fontWeight = FontWeight.Normal,
    fontFamily = if (isCodeFormat) FontFamily.Monospace else FontFamily.Default
)

private fun noteBodyPlaceholder(isCodeFormat: Boolean, codeLanguage: String): String =
    if (isCodeFormat) "Code ($codeLanguage)" else "Write your note…"

@Composable
fun NoteSelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        label = {
            Text(
                text = label,
                fontSize = 13.sp,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        )
    )
}
